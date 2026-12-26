package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface TimesheetMailStatusRepository extends JpaRepository<TimesheetMailStatus, Long> {

    List<TimesheetMailStatus> findByPeriod(String period);

    List<TimesheetMailStatus> findByStatusIn(Collection<TimesheetMailStatus.Status> statuses);
}
