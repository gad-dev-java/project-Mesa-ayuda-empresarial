package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.Technician;

import java.util.List;
import java.util.UUID;

public interface TechnicianDirectoryPort {
    List<Technician> activeTechnicians();

    boolean isActiveTechnician(UUID userId);
}
