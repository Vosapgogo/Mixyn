package com.mixyn.app.api.dto;

import java.util.List;

/** The fixed lists of patterns and materials. */
public class FabricsDto {
    public List<Choice> patterns;
    public List<Choice> materials;

    public static class Choice {
        public String code;
        public String label;
    }
}
