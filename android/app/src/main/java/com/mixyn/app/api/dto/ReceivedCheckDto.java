package com.mixyn.app.api.dto;

import java.util.List;

/** A friend's OutfitCHECK sent to the user: their own stars (0: none) and whether they may still rate. */
public class ReceivedCheckDto {
    public long id;
    public PersonDto from;
    public String sentAt;
    public List<String> tags;
    public List<String> seasons;
    public int myStars;
    public boolean canRate;
}
