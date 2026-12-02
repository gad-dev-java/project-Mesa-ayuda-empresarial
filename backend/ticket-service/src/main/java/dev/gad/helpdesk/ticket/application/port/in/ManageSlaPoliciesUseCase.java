package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.SlaPolicyView;
import dev.gad.helpdesk.ticket.application.dto.UpdateSlaPolicyCommand;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import java.util.List;
import java.util.Set;

public interface ManageSlaPoliciesUseCase {
    List<SlaPolicyView> list(Set<String> roles);

    SlaPolicyView update(Priority priority, UpdateSlaPolicyCommand command, Set<String> roles);
}
