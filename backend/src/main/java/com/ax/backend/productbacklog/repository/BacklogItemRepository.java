package com.ax.backend.productbacklog.repository;
import com.ax.backend.productbacklog.model.entity.BacklogItemEntity;
import com.ax.backend.enums.Status;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
@Repository
public interface BacklogItemRepository extends JpaRepository<BacklogItemEntity, Long> {
    boolean existsByTitle(String title);

    // Used for validation during updates
    boolean existsByTitleAndIdNot(String title, Long id);
    List<BacklogItemEntity> findByStatusOrderByPriority(Status status);

}