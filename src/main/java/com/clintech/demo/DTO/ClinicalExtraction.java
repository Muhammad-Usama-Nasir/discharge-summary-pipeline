package com.clintech.demo.DTO;

import java.util.List;

public record ClinicalExtraction(
        List<Item> diagnoses,
        List<Item> procedures,
        List<Item> medications,
        List<Item> followUps) {

    public record Item(String text, int sourcePage) {}
}
