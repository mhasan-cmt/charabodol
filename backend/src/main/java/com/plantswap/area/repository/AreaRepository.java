package com.plantswap.area.repository;

import com.plantswap.area.domain.Area;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AreaRepository extends JpaRepository<Area, Long> {

    List<Area> findByActiveTrueOrderBySortOrder();
}
