package com.foresight.dto;

import com.foresight.domain.Relation;
import jakarta.validation.constraints.*;
import java.util.List;

public final class Requests {
    private Requests() {}

    public record Register(
            @NotBlank(message = "请输入用户名") @Pattern(regexp = "^[A-Za-z0-9_]{4,32}$", message = "用户名须为4–32位字母、数字或下划线") String username,
            @NotNull(message = "请输入密码") @Size(min = 6, max = 64, message = "密码长度须为6–64位") String password,
            @Size(max = 32, message = "昵称不能超过32个字符") String nickname,
            @NotBlank(message = "请填写手机号") @Pattern(regexp = "^1[3-9]\\d{9}$", message = "请输入有效的11位中国大陆手机号") String phone,
            @NotBlank(message = "缺少设备标识") @Size(min = 16, max = 128, message = "设备标识长度须为16–128位") String deviceId) {
        public Register {
            phone = phone == null ? null : phone.trim();
            deviceId = deviceId == null ? null : deviceId.trim();
        }
    }

    public record Login(@NotBlank(message = "请输入用户名") String username, @NotEmpty(message = "请输入密码") String password) {}

    public record UpdateMe(@Size(min = 1, max = 32, message = "昵称长度须为1–32个字符") String nickname, ChartOptions preferences) {}

    public record ChangePassword(@NotEmpty(message = "请输入原密码") String oldPassword,
                                 @NotNull(message = "请输入新密码") @Size(min = 6, max = 64, message = "密码长度须为6–64位") String newPassword) {}

    public record Calculate(@NotNull(message = "请提供出生信息") BirthInput birth, ChartOptions options) {}

    public record ProfileUpsert(
            @NotBlank(message = "请输入档案名称") @Size(max = 32, message = "档案名称不能超过32个字符") String name,
            Relation relation,
            @NotNull(message = "请提供出生信息") BirthInput birth,
            ChartOptions options,
            @Size(max = 255, message = "备注不能超过255个字符") String remark) {}

    public record Reading(Long profileId, BirthInput birth, ChartOptions options, String topic, Integer targetYear, Boolean save, Integer decadeIndex) {}

    public record BatchReading(Long profileId, BirthInput birth, ChartOptions options, List<String> topics, Integer targetYear, Boolean save, Integer decadeIndex) {}

    public record Favorite(@NotNull(message = "请提供 favorite") Boolean favorite) {}

    public record Share(Boolean showBirthDate) {}
}
