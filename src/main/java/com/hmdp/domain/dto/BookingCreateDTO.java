package com.hmdp.domain.dto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class BookingCreateDTO {

    @NotNull(message = "店铺不能为空")
    private Long shopId;

    @NotNull(message = "预约日期不能为空")
    @FutureOrPresent(message = "不能预约已经过去的日期")
    private LocalDate bookingDate;

    @NotBlank(message = "预约时段不能为空")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "时段格式应为 HH:mm")
    private String timeSlot;

    @NotNull(message = "人数不能为空")
    @Min(value = 1, message = "人数至少 1 人")
    @Max(value = 20, message = "单次预约最多 20 人")
    private Integer people;

    @NotBlank(message = "联系人不能为空")
    @Size(max = 32, message = "联系人姓名太长")
    private String contactName;

    @NotBlank(message = "联系电话不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String contactPhone;

    @Size(max = 255, message = "备注太长")
    private String remark;
}