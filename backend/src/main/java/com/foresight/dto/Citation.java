package com.foresight.dto;

public record Citation(String book, String chapter, Integer lineStart, Integer lineEnd, String quote, String note) {}
