def verify_evidence(report: str, flags: Flags) -> tuple[Flags, tuple[str, ...]]:
    """Clear known observations without an exact, consecutive quote in the original.

    Do not normalise case, whitespace, spelling or Unicode for this comparison.
    A matching quote proves text provenance, not that the flag interprets it correctly.
    """
    observations = flags.model_dump(exclude_unset=True)
    cleared = tuple(
        name for name, observation in observations.items()
        if observation["value"] != "unknown" and (
            observation["evidence"] not in report
            or (observation["value"] == "yes" and name in BODY_PART and not BODY_PART[name].search(observation["evidence"]))
            or armed_without_attack(name, observation))
    )
    for name in cleared:
        del observations[name]
    return Flags.model_validate(observations), cleared
