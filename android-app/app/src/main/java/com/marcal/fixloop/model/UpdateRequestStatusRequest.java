package com.marcal.fixloop.model;

import com.google.gson.annotations.SerializedName;

public class UpdateRequestStatusRequest {
    @SerializedName("xat_id")
    private int chatId;

    @SerializedName("usuari_id")
    private int userId;

    @SerializedName("accio")
    private String action;

    public UpdateRequestStatusRequest(int chatId, int userId, String action){
        this.chatId = chatId;
        this.userId = userId;
        this.action = action;
    }
}
