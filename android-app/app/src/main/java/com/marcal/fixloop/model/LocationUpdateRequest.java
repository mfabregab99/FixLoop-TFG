package com.marcal.fixloop.model;

import com.google.gson.annotations.SerializedName;

public class LocationUpdateRequest {
    @SerializedName("user_id")
    private int userId;

    @SerializedName("latitud")
    private double latitud;

    @SerializedName("longitud")
    private double longitud;

    public LocationUpdateRequest(int userId, double latitud, double longitud) {
        this.userId = userId;
        this.latitud = latitud;
        this.longitud = longitud;
    }
}
