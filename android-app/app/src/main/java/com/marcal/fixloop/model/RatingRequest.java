package com.marcal.fixloop.model;

import com.google.gson.annotations.SerializedName;

public class RatingRequest {

    @SerializedName("sollicitud_id")
    private int requestId;

    @SerializedName("autor_id")
    private int authorId;

    @SerializedName("reparador_id")
    private int repairerId;

    @SerializedName("puntuacio")
    private int rating;

    @SerializedName("comentari")
    private String comment;

    public RatingRequest(int requestId, int authorId, int repairerId, int rating, String comment) {
        this.requestId = requestId;
        this.authorId = authorId;
        this.repairerId = repairerId;
        this.rating = rating;
        this.comment = comment;
    }

    public int getRequestId() {
        return requestId;
    }

    public int getAuthorId() {
        return authorId;
    }

    public int getRepairerId() {
        return repairerId;
    }

    public int getRating() {
        return rating;
    }

    public String getComment() {
        return comment;
    }
}