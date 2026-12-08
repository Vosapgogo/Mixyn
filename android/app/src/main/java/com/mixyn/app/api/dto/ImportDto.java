package com.mixyn.app.api.dto;

import java.util.List;

/** How far a batch of photos is, and what has come out of it so far. */
public class ImportDto {
    public long id;
    /** Photos the backend has received, and how many of them are through. */
    public int total;
    public int processed;
    public List<Draft> drafts;
    /** One line for each photo nothing came out of. */
    public List<String> problems;

    /** A piece found, not yet in the wardrobe. */
    public static class Draft {
        public long id;
        /** Path on the backend; use ApiClient.imageUrl(...). */
        public String imageUrl;
        /** "Blazer", or null when the AI couldn't tell. */
        public String typeLabel;
        /** Partly hidden in its photo, so its picture may be incomplete. */
        public boolean partial;
    }
}
