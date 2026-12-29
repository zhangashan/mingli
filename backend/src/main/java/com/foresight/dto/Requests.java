package com.foresight.dto;

import com.foresight.domain.Relation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public final class Requests {
    private Requests() {}

    public record Register(
            @NotBlank(message = "请输入用户名") @Pattern(regexp = "^[A-Za-z0-9_]{4,32}$", message = "用户名须为4–32位字母、数字或下划线") String username,
            @NotNull(message = "请输入密码") @Size(min = 8, max = 64, message = "密码长度须为8–64位，且包含字母与数字") String password,
            @Size(max = 32, message = "昵称不能超过32个字符") String nickname,
            @NotBlank(message = "请填写手机号") @Pattern(regexp = "^1[3-9]\\d{9}$", message = "请输入有效的11位中国大陆手机号") String phone,
            @NotBlank(message = "缺少设备标识") @Size(min = 16, max = 128, message = "设备标识长度须为16–128位") String deviceId,
            @Size(max = 2048, message = "人机验证令牌过长") String captchaToken,
            @Size(max = 64, message = "邀请码过长") String inviteCode) {
        public Register {
            phone = phone == null ? null : phone.trim();
            deviceId = deviceId == null ? null : deviceId.trim();
            captchaToken = captchaToken == null ? null : captchaToken.trim();
            inviteCode = inviteCode == null ? null : inviteCode.trim();
        }
        public Register(String username, String password, String nickname, String phone, String deviceId, String captchaToken) {
            this(username, password, nickname, phone, deviceId, captchaToken, null);
        }
        public Register(String username, String password, String nickname, String phone, String deviceId) {
            this(username, password, nickname, phone, deviceId, null);
        }
    }

    public record Login(@NotBlank(message = "请输入用户名") @Size(max = 64, message = "用户名过长") String username,
                        @NotEmpty(message = "请输入密码") @Size(max = 128, message = "密码过长") String password) {}

    public record UpdateMe(@Size(min = 1, max = 32, message = "昵称长度须为1–32个字符") String nickname, @Valid ChartOptions preferences) {}

    public record ChangePassword(@NotEmpty(message = "请输入原密码") String oldPassword,
                                 @NotNull(message = "请输入新密码") @Size(min = 8, max = 64, message = "密码长度须为8–64位，且包含字母与数字") String newPassword) {}

    public record Calculate(@NotNull(message = "请提供出生信息") @Valid BirthInput birth, @Valid ChartOptions options) {}

    public record ProfileUpsert(
            @NotBlank(message = "请输入档案名称") @Size(max = 32, message = "档案名称不能超过32个字符") String name,
            Relation relation,
            @NotNull(message = "请提供出生信息") @Valid BirthInput birth,
            @Valid ChartOptions options,
            @Size(max = 255, message = "备注不能超过255个字符") String remark) {}

    public record Reading(
            Long profileId,
            @Valid BirthInput birth,
            @Valid ChartOptions options,
            @NotBlank(message = "请提供专项 topic") @Size(max = 32, message = "专项名称过长") String topic,
            Integer targetYear,
            Boolean save,
            Integer decadeIndex,
            Boolean includeSanming) {
        public Reading(Long profileId, BirthInput birth, ChartOptions options, String topic, Integer targetYear, Boolean save, Integer decadeIndex) {
            this(profileId, birth, options, topic, targetYear, save, decadeIndex, null);
        }
    }

    public record BatchReading(
            Long profileId,
            @Valid BirthInput birth,
            @Valid ChartOptions options,
            @NotEmpty(message = "请选择专项") @Size(max = 32, message = "专项数量过多") List<@NotBlank(message = "专项不能为空") @Size(max = 32, message = "专项名称过长") String> topics,
            Integer targetYear,
            Boolean save,
            Integer decadeIndex,
            Boolean includeSanming) {
        public BatchReading(Long profileId, BirthInput birth, ChartOptions options, List<String> topics, Integer targetYear, Boolean save, Integer decadeIndex) {
            this(profileId, birth, options, topics, targetYear, save, decadeIndex, null);
        }
    }

    /**
     * 《三命通会》独立推算。chartId 为已保存推算记录的 recordId（数字或数字字符串）；
     * 未保存的命盘可改传 profileId 或 birth（与 POST /readings 一致），二者只能择一。
     */
    public record SanmingReading(
            @Positive(message = "chartId 无效") Long chartId,
            @Size(max = 8, message = "模块数量过多") List<@NotBlank(message = "模块不能为空") @Size(max = 32, message = "模块名称过长") String> modules,
            Long profileId,
            @Valid BirthInput birth,
            @Valid ChartOptions options) {}

    public record Favorite(@NotNull(message = "请提供 favorite") Boolean favorite) {}

    public record Share(Boolean showBirthDate) {}
}
