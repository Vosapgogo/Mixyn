package com.mixyn.app.api.dto;

import androidx.annotation.Nullable;

/** The token Google gave the app, then what the server asked for next: the account's password, or the city and age. */
public class GoogleRequest {
    public final String idToken;
    @Nullable
    public String password;
    @Nullable
    public String city;
    @Nullable
    public String country;
    @Nullable
    public Double latitude;
    @Nullable
    public Double longitude;
    @Nullable
    public Boolean adult;

    public GoogleRequest(String idToken) {
        this.idToken = idToken;
    }

    public GoogleRequest withPassword(String password) {
        this.password = password;
        return this;
    }

    public GoogleRequest withCity(CityDto city, boolean adult) {
        this.city = city.name;
        this.country = city.country;
        this.latitude = city.latitude;
        this.longitude = city.longitude;
        this.adult = adult;
        return this;
    }
}
