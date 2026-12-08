package com.mixyn.app.api.dto;

import java.util.List;

/** The user's own code, their friends, and who waits for their answer. */
public class FriendsDto {
    public String code;
    public List<PersonDto> friends;
    public List<PersonDto> requests;
}
