package ark.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ark.entity.VeoAccount;

@Repository
public interface VeoAccountRepository extends JpaRepository<VeoAccount, Long> {
    List<VeoAccount> findAllByOrderByNameAsc();

    Optional<VeoAccount> findByNameIgnoreCase(String name);
}
