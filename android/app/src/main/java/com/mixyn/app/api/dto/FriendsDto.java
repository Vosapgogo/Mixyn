package com.mixyn.app.api.dto;

import java.util.List;

/** The user's own code, their friends, who waits for their answer, and their groups. */
public class FriendsDto {
    public String code;
    public List<PersonDto> friends;
    public List<PersonDto> requests;
    public List<GroupDto> groups;
}
