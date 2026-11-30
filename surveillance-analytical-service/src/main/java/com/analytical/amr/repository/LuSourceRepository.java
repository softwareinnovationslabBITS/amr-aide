package com.analytical.amr.repository;

import com.analytical.amr.entity.LuSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LuSourceRepository extends JpaRepository<LuSource, Long> {
}
