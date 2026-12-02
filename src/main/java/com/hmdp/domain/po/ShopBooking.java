package com.hmdp.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_shop_booking")
public class ShopBooking implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_CONFIRMED = 1;
    public static final int STATUS_COMPLETED = 2;
    public static final int STATUS_CANCELLED = 3;
    public static final int STATUS_REJECTED = 4;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long shopId;

    private Long userId;

    /** 预约日期 */
    private LocalDate bookingDate;

    /** 时段，例如 18:00 */
    private String timeSlot;

    /** 人数 */
    private Integer people;

    private String contactName;

    private String contactPhone;

    private String remark;

    /** 0待确认 1已确认 2已完成 3已取消 4已拒绝 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 展示用：店铺名，不落库 */
    @TableField(exist = false)
    private String shopName;
}