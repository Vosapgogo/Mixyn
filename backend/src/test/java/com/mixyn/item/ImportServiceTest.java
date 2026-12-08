package com.mixyn.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

import com.mixyn.common.ApiException;
import com.mixyn.storage.ImageStorage;

/**
 * Tests the rules of a batch import: it is its owner's only, nothing reaches the wardrobe before it is
 * accepted, a photo that fails says why, and nothing is left behind when it is cancelled.
 * The repositories and the pipeline are stand-ins; no Spring, no database, no network.
 */
class ImportServiceTest {

    private static final long USER = 7L;
    private static final long IMPORT = 3L;

    private final ImportJobRepository imports = mock(ImportJobRepository.class);
    private final ImportPhotoRepository photos = mock(ImportPhotoRepository.class);
    private final ImportDraftRepository drafts = mock(ImportDraftRepository.class);
    private final ItemRepository items = mock(ItemRepository.class);
    private final ItemService pipeline = mock(ItemService.class);
    private final ImageStorage storage = mock(ImageStorage.class);
    private final ImportService service = new ImportService(imports, photos, drafts, items, pipeline, storage,
            TransactionOperations.withoutTransaction(), Runnable::run);

    private final ImportJob job = new ImportJob(USER);
    private ImportPhoto photo;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(job, "id", IMPORT);
        when(imports.findById(IMPORT)).thenReturn(Optional.of(job));
        when(imports.findLockedById(IMPORT)).thenReturn(Optional.of(job));
        photo = new ImportPhoto(IMPORT, new byte[] {1});
        ReflectionTestUtils.setField(photo, "id", 11L);
        when(photos.findById(11L)).thenReturn(Optional.of(photo));
    }

    @Test
    void aProcessedPhotoBecomesADraftNotAnItem() {
        when(pipeline.prepareAll(eq(USER), any(), eq(false))).thenReturn(List.of(piece("a.png", false)));

        service.process(11L);

        ArgumentCaptor<ImportDraft> draft = ArgumentCaptor.forClass(ImportDraft.class);
        verify(drafts).save(draft.capture());
        assertEquals("a.png", draft.getValue().getImageFile());
        assertEquals(ImportPhoto.Status.DONE, photo.getStatus());
        verify(items, never()).save(any());
    }

    @Test
    void aPhotoOfSeveralPiecesGivesADraftForEach() {
        when(pipeline.prepareAll(eq(USER), any(), eq(false)))
                .thenReturn(List.of(piece("top.png", false), piece("skirt.png", true)));

        service.process(11L);

        ArgumentCaptor<ImportDraft> draft = ArgumentCaptor.forClass(ImportDraft.class);
        verify(drafts, org.mockito.Mockito.times(2)).save(draft.capture());
        assertEquals(List.of("top.png", "skirt.png"),
                draft.getAllValues().stream().map(ImportDraft::getImageFile).toList());
        assertEquals(List.of(false, true), draft.getAllValues().stream().map(ImportDraft::isPartial).toList());
        assertEquals(ImportPhoto.Status.DONE, photo.getStatus());
    }

    @Test
    void aPhotoThatFailsSaysWhy() {
        when(pipeline.prepareAll(eq(USER), any(), anyBoolean())).thenThrow(
                new ApiException(HttpStatus.BAD_REQUEST, "not_single_item", "There are several pieces"));

        service.process(11L);

        assertEquals(ImportPhoto.Status.FAILED, photo.getStatus());
        assertEquals("There are several pieces", photo.getErrorMessage());
        verify(drafts, never()).save(any());
    }

    @Test
    void nothingStaysFromAPhotoCancelledWhileProcessing() {
        when(imports.findLockedById(IMPORT)).thenReturn(Optional.empty());
        when(pipeline.prepareAll(eq(USER), any(), anyBoolean()))
                .thenReturn(List.of(piece("a.png", false), piece("b.png", true)));

        service.process(11L);

        verify(drafts, never()).save(any());
        verify(storage).delete("a.png");
        verify(storage).delete("b.png");
    }

    @Test
    void acceptingAddsTheChosenPiecesAndDeletesTheRest() {
        ImportDraft keep = draft(1L, "keep.png");
        ImportDraft leave = draft(2L, "leave.png");
        when(drafts.findByImportIdOrderById(IMPORT)).thenReturn(List.of(keep, leave));
        when(items.save(any(Item.class))).thenAnswer(call -> call.getArgument(0));

        List<Item> added = service.accept(USER, IMPORT, Set.of(1L, 99L));

        assertEquals(List.of("keep.png"), added.stream().map(Item::getImageFile).toList());
        assertEquals(List.of(ItemColor.BLACK), added.get(0).getColors());
        verify(storage).delete("leave.png");
        verify(storage, never()).delete("keep.png");
        verify(imports).deleteById(IMPORT);
    }

    @Test
    void cantAcceptWhilePhotosAreStillWaiting() {
        when(photos.countByImportIdAndStatus(IMPORT, ImportPhoto.Status.QUEUED)).thenReturn(1L);

        ApiException refused = assertThrows(ApiException.class, () -> service.accept(USER, IMPORT, Set.of()));

        assertEquals("still_processing", refused.getCode());
        verify(imports, never()).deleteById(any());
    }

    @Test
    void someoneElsesImportIsNotFound() {
        for (Runnable call : List.<Runnable>of(
                () -> service.get(8L, IMPORT),
                () -> service.discard(8L, IMPORT),
                () -> service.accept(8L, IMPORT, Set.of()))) {
            ApiException refused = assertThrows(ApiException.class, call::run);
            assertEquals("not_found", refused.getCode());
        }
        verify(imports, never()).deleteById(any());
    }

    @Test
    void takesOnlyPhotosAndOnlySoMany() {
        byte[] jpeg = new byte[12];
        jpeg[0] = (byte) 0xFF;
        jpeg[1] = (byte) 0xD8;
        assertEquals("invalid_image",
                assertThrows(ApiException.class, () -> service.addPhoto(USER, IMPORT, new byte[12])).getCode());
        when(photos.countByImportId(IMPORT)).thenReturn((long) ImportService.MAX_PHOTOS);
        assertEquals("too_many_photos",
                assertThrows(ApiException.class, () -> service.addPhoto(USER, IMPORT, jpeg)).getCode());
        verify(photos, never()).save(any());
    }

    private static ItemService.Prepared piece(String file, boolean partial) {
        return new ItemService.Prepared(item(file), partial);
    }

    private static Item item(String file) {
        return new Item(USER, file, null, Category.TOP, List.of(ItemColor.BLACK));
    }

    private static ImportDraft draft(long id, String file) {
        ImportDraft draft = new ImportDraft(IMPORT, item(file), false);
        ReflectionTestUtils.setField(draft, "id", id);
        return draft;
    }
}
