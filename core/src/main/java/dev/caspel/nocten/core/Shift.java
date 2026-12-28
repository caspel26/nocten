package dev.caspel.nocten.core;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** Resolves a profile from context. A manual override wins until cleared. */
public final class Shift<C> {
    public record Rule<C>(String profile, int priority, Predicate<C> matches) {
        public Rule {
            Objects.requireNonNull(profile);
            Objects.requireNonNull(matches);
        }
    }

    private final String fallback;
    private final List<Rule<C>> rules;
    private String override;

    public Shift(String fallback, List<Rule<C>> rules) {
        this.fallback = Objects.requireNonNull(fallback);
        this.rules = rules.stream().sorted(Comparator.comparingInt(Rule<C>::priority).reversed()).toList();
    }

    public void setOverride(String profile) { override = profile; }
    public String override() { return override; }

    /** Equal priorities resolve in input order. */
    public String resolve(C context) {
        if (override != null) return override;
        for (int i = 0; i < rules.size(); i++) {
            Rule<C> rule = rules.get(i);
            if (rule.matches().test(context)) return rule.profile();
        }
        return fallback;
    }
}
