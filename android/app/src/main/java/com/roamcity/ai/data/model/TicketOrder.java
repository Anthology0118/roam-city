package com.roamcity.ai.data.model;

import java.io.Serializable;

public class TicketOrder implements Serializable {
    public String id;
    public String spotId;
    public String spotName;
    public String visitDate;
    public String sessionSlot;
    public String ticketType;
    public int count;
    public String visitorName;
    public String phone;
    public String idCardMasked;
    public String email;
    public int totalPrice;
    public String status; // "CONFIRMED" or "CANCELLED"
    public String createdAt;
}
