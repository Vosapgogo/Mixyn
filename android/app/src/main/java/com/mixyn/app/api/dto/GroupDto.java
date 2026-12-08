package com.mixyn.app.api.dto;

import java.util.List;

/** One of the user's own groups of friends. */
public class GroupDto {
    public long id;
    public String name;
    public List<Long> memberIds;
}
