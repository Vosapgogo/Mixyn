package com.mixyn.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.mixyn.common.ApiException;
import com.mixyn.item.ItemDtos.ImportResponse;
import com.mixyn.item.ItemService.Prepared;
import com.mixyn.storage.ImageStorage;

import jakarta.annotation.PreDestroy;

/**
 * Adding several photos at once. The app starts an import and uploads the photos one by one; each goes
 * into a queue that is processed one photo at a time (the same pipeline as a single upload), so a big
 * batch doesn't swamp background removal or the AI. What comes out are drafts: nothing is in the
 * wardrobe until the user accepts it.
 */
@Service
public class ImportService {

    static final int MAX_PHOTOS = 20;

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    private final ImportJobRepository imports;
    private final ImportPhotoRepository photos;
    private final ImportDraftRepository drafts;
    private final ItemRepository items;
    private final ItemService itemService;
    private final ImageStorage storage;
    private final TransactionOperations transactions;
    private final Executor queue;

    @Autowired
    public ImportService(ImportJobRepository imports, ImportPhotoRepository photos, ImportDraftRepository drafts,
            ItemRepository items, ItemService itemService, ImageStorage storage, TransactionOperations transactions) {
        this(imports, photos, drafts, items, itemService, storage, transactions,
                Executors.newSingleThreadExecutor(task -> {
                    Thread thread = new Thread(task, "imports");
                    thread.setDaemon(true);
                    return thread;
                }));
    }

    ImportService(ImportJobRepository imports, ImportPhotoRepository photos, ImportDraftRepository drafts,
            ItemRepository items, ItemService itemService, ImageStorage storage, TransactionOperations transactions,
            Executor queue) {
        this.imports = imports;
        this.photos = photos;
        this.drafts = drafts;
        this.items = items;
        this.itemService = itemService;
        this.storage = storage;
        this.transactions = transactions;
        this.queue = queue;
    }

    /** A new import. An older one the user walked away from is thrown out with its drafts. */
    public ImportResponse start(Long userId) {
        discardAll(userId);
        ImportJob job = imports.save(new ImportJob(userId));
        return response(job);
    }

    public ImportResponse addPhoto(Long userId, Long importId, byte[] photo) {
        if (!ItemService.looksLikeImage(photo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_image", "This file isn't a photo we can read");
        }
        Long photoId = transactions.execute(tx -> {
            ImportJob job = own(userId, importId);
            if (photos.countByImportId(job.getId()) >= MAX_PHOTOS) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "too_many_photos",
                        "Add up to " + MAX_PHOTOS + " photos at a time");
            }
            return photos.save(new ImportPhoto(job.getId(), photo)).getId();
        });
        queue.execute(() -> process(photoId)); // only now is the photo committed for the worker to read
        return get(userId, importId);
    }

    public ImportResponse get(Long userId, Long importId) {
        return transactions.execute(tx -> response(own(userId, importId)));
    }

    /** The chosen drafts become wardrobe items; the rest are thrown out and the import is over. */
    public List<Item> accept(Long userId, Long importId, Set<Long> chosen) {
        List<String> unwanted = new ArrayList<>();
        List<Item> added = transactions.execute(tx -> {
            own(userId, importId);
            if (photos.countByImportIdAndStatus(importId, ImportPhoto.Status.QUEUED) > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "still_processing",
                        "Some photos are still being processed");
            }
            List<Item> saved = new ArrayList<>();
            for (ImportDraft draft : drafts.findByImportIdOrderById(importId)) {
                if (chosen.contains(draft.getId())) {
                    saved.add(items.save(draft.toItem(userId)));
                } else {
                    unwanted.add(draft.getImageFile());
                }
                drafts.delete(draft);
            }
            photos.deleteByImportId(importId);
            imports.deleteById(importId);
            return saved;
        });
        unwanted.forEach(storage::delete);
        return added;
    }

    /** Throws an import out, whether or not its photos are processed yet. */
    public void discard(Long userId, Long importId) {
        List<String> files = new ArrayList<>();
        transactions.executeWithoutResult(tx -> {
            own(userId, importId);
            for (ImportDraft draft : drafts.findByImportIdOrderById(importId)) {
                files.add(draft.getImageFile());
                drafts.delete(draft);
            }
            photos.deleteByImportId(importId);
            imports.deleteById(importId);
        });
        files.forEach(storage::delete);
    }

    /** Every import of the user, with the pictures of its drafts. */
    public void discardAll(Long userId) {
        for (ImportJob job : imports.findByUserId(userId)) {
            discard(userId, job.getId());
        }
    }

    /** Photos still waiting when the server stopped are processed after it starts again. */
    @EventListener(ApplicationReadyEvent.class)
    void resume() {
        photos.queuedIds().forEach(id -> queue.execute(() -> process(id)));
    }

    /** One photo of the queue: a draft comes out of it, or the reason there is none. */
    void process(Long photoId) {
        try {
            ImportPhoto photo = photos.findById(photoId).orElse(null);
            if (photo == null || photo.getStatus() != ImportPhoto.Status.QUEUED) {
                return;
            }
            ImportJob job = imports.findById(photo.getImportId()).orElse(null);
            if (job == null) {
                return;
            }
            List<Prepared> pieces = List.of();
            String problem = null;
            try {
                pieces = itemService.prepareAll(job.getUserId(), photo.getData(), false);
            } catch (ApiException e) {
                problem = e.getMessage();
            } catch (RuntimeException e) {
                log.warn("Import photo {} failed", photoId, e);
                problem = "We couldn't process this photo";
            }
            finish(photoId, job.getId(), pieces, problem);
        } catch (RuntimeException e) {
            log.warn("Import photo {} could not be recorded", photoId, e);
        }
    }

    /** One photo is through: its pieces become drafts, or the photo is marked as failed. */
    private void finish(Long photoId, Long importId, List<Prepared> pieces, String problem) {
        boolean kept = transactions.execute(tx -> {
            // The user may have cancelled while the photo was being processed.
            if (imports.findLockedById(importId).isEmpty()) {
                return false;
            }
            ImportPhoto photo = photos.findById(photoId).orElse(null);
            if (photo == null) {
                return false;
            }
            if (pieces.isEmpty()) {
                photo.failed(problem);
            } else {
                pieces.forEach(piece -> drafts.save(new ImportDraft(importId, piece.item(), piece.partial())));
                photo.done();
            }
            photos.save(photo);
            return true;
        });
        if (!kept) {
            pieces.forEach(piece -> storage.delete(piece.item().getImageFile()));
        }
    }

    /** The import, locked; someone else's is "not found", so ids can't be probed. */
    private ImportJob own(Long userId, Long importId) {
        return imports.findLockedById(importId)
                .filter(job -> job.getUserId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found", "Import not found"));
    }

    private ImportResponse response(ImportJob job) {
        Long id = job.getId();
        long total = photos.countByImportId(id);
        long waiting = photos.countByImportIdAndStatus(id, ImportPhoto.Status.QUEUED);
        List<String> problems = photos.findByImportIdAndStatusOrderById(id, ImportPhoto.Status.FAILED).stream()
                .map(ImportPhoto::getErrorMessage).toList();
        return ImportResponse.of(id, total, total - waiting, drafts.findByImportIdOrderById(id), problems);
    }

    @PreDestroy
    void stop() {
        if (queue instanceof ExecutorService service) {
            service.shutdownNow();
        }
    }
}
