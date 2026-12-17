package com.manny.fitness.model;

import jakarta.persistence.*;

// One climb inside a session. The child side: the foreign key column climb_session_id lives here.
@Entity
@Table(name = "climbs")
public class Climb {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "climb_session_id", nullable = false)
    private ClimbSession climbSession;

    // VB = -1, V0 = 0, V1 = 1 ... (the database allows -1 to 17)
    @Column(nullable = false)
    private Integer grade;

    @Column(nullable = false)
    private Integer attempts;

    @Column(nullable = false)
    private boolean sent;

    protected Climb() {
    }

    public Climb(Integer grade, Integer attempts, boolean sent) {
        this.grade = grade;
        this.attempts = attempts;
        this.sent = sent;
    }

    public Long getId() {
        return id;
    }

    public ClimbSession getClimbSession() {
        return climbSession;
    }

    public void setClimbSession(ClimbSession climbSession) {
        this.climbSession = climbSession;
    }

    public Integer getGrade() {
        return grade;
    }

    public Integer getAttempts() {
        return attempts;
    }

    public boolean isSent() {
        return sent;
    }
}
