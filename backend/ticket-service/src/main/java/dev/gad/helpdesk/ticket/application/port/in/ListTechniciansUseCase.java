package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.Technician;
import java.util.List;
import java.util.Set;

public interface ListTechniciansUseCase {
    List<Technician> technicians(Set<String> roles);
}
