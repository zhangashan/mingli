package com.foresight.dto;

import jakarta.validation.constraints.Size;

public record Birthplace(@Size(max = 12, message = "出生地编码无效") String code,
                         @Size(max = 64, message = "出生地名称过长") String name, Double longitude) {}
