package com.foresight.repository;

import com.foresight.entity.BirthplaceEntity;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.*;

public interface BirthplaceRepository extends JpaRepository<BirthplaceEntity, String> {
    List<BirthplaceEntity> findAllByOrderBySortOrderAscCodeAsc();
}
