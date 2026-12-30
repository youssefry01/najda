@Transactional(propagation = Propagation.MANDATORY)
public void requireOwner(Incident incident, Long dispatcherId) {
    if (CLOSED.contains(incident.getStatus()) || incident.isOwnedBy(dispatcherId)) {
        return;
    }
    if (incident.getOwner() != null) {
        throw new ConflictException(incident.getOwner().getFullName()
                + " is handling this incident. Take it over first if you need to act on it.");
    }
    User dispatcher = userRepository.findById(dispatcherId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    setOwner(incident, dispatcher);
    timeline.record(incident, IncidentEventType.TAKEN, dispatcher);
}
