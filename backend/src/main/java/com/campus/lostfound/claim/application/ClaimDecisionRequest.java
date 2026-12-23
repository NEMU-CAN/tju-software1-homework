package com.campus.lostfound.claim.application;

public record ClaimDecisionRequest(String action, String decisionNote, Integer version) {
}
