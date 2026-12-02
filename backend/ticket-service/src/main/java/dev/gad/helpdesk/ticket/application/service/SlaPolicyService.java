package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.SlaPolicyView;
import dev.gad.helpdesk.ticket.application.dto.UpdateSlaPolicyCommand;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.in.ManageSlaPoliciesUseCase;
import dev.gad.helpdesk.ticket.application.port.out.SlaPolicyPort;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.SlaPolicy;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SlaPolicyService implements ManageSlaPoliciesUseCase {
    private final SlaPolicyPort policies;
    private final Clock clock;

    public SlaPolicyService(SlaPolicyPort policies, Clock clock) {
        this.policies = policies;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SlaPolicyView> list(Set<String> roles) {
        requireAdmin(roles);
        return policies.findAll();
    }

    @Override
    @Transactional
    public SlaPolicyView update(Priority priority, UpdateSlaPolicyCommand command, Set<String> roles) {
        requireAdmin(roles);
        if (command == null) throw TicketFailure.invalidInput();
        SlaPolicy policy = new SlaPolicy(priority, command.responseMinutes(), command.resolutionMinutes());
        return policies.upsert(policy, clock.instant());
    }

    private static void requireAdmin(Set<String> roles) {
        if (roles == null || !roles.contains("ADMIN")) throw TicketFailure.forbidden();
    }
}
