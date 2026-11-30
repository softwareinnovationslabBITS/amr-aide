package com.analytical.amr.repository;

import com.analytical.amr.entity.LuSpecialty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LuSpecialtyRepository extends JpaRepository<LuSpecialty, Long> {
}
