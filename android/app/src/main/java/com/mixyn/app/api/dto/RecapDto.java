package com.mixyn.app.api.dto;

import java.util.List;

/** The last finished month: the best of the user and their friends, best first; either list may be empty. */
public class RecapDto {
    public String month; // YYYY-MM
    public List<Place> people;
    public List<Photo> photos;

    public static class Place {
        public PersonDto person;
        public boolean me;
        public int stars;
    }

    public static class Photo {
        public long checkId;
        public PersonDto person;
        public boolean me;
        public int stars;
    }
}
