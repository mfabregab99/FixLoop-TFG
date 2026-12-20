package com.marcal.fixloop.model;

import com.google.gson.annotations.SerializedName;

public class ChatStateResponse {

    @SerializedName("status")
    private String status;

    @SerializedName("xat_id")
    private int chatId;

    @SerializedName("sollicitud_id")
    private int requestId;

    @SerializedName("client_id")
    private int clientId;

    @SerializedName("reparador_id")
    private int repairerId;

    @SerializedName("titol_sollicitud")
    private String requestTitle;

    @SerializedName("estat")
    private String requestStatus;

    @SerializedName("ja_valorada")
    private boolean alreadyRated;

    public boolean isSuccess() {
        return "success".equals(status);
    }

    public int getChatId() { return chatId; }
    public int getRequestId() { return requestId; }
    public int getClientId() { return clientId; }
    public int getRepairerId() { return repairerId; }
    public String getRequestTitle() { return requestTitle; }
    public String getRequestStatus() { return requestStatus; }
    public boolean isAlreadyRated() { return alreadyRated; }
}