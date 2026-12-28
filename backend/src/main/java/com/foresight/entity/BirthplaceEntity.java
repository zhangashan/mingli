package com.foresight.entity;

import com.foresight.domain.*;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.*;

@Entity
@Table(name = "birthplaces")
public class BirthplaceEntity {
    @Id
    private String code;
    private String parentCode;
    private String name;
    private BigDecimal longitude;
    private int sortOrder;

    public String getCode() { return code; }
    public void setCode(String v) { this.code = v; }
    public String getParentCode() { return parentCode; }
    public void setParentCode(String v) { this.parentCode = v; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal v) { this.longitude = v; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int v) { this.sortOrder = v; }
}
