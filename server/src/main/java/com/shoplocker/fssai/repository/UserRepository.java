package com.shoplocker.fssai.repository;

import com.shoplocker.fssai.entity.Role;
import com.shoplocker.fssai.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailId(String emailId);

    boolean existsByEmailId(String emailId);

    boolean existsByMobileNumber(String mobileNumber);

    Optional<User> findByMobileNumber(String mobileNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    List<User> findByCreatedByAdminIdAndRole(Long adminId, Role role);

    Optional<User> findByManagerCode(String managerCode);

    boolean existsByManagerCode(String managerCode);

    List<User> findByContactEmailPendingTrueOrContactMobilePendingTrue();

    List<User> findByContactMobilePendingTrue();
}
