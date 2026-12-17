package com.manny.fitness.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// One visit to a climbing gym. It owns a list of climbs (the parent side of a one-to-many).
@Entity
@Table(name = "climb_sessions")
public class ClimbSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Always sent by the client. Nothing in the backend fills it in from the server's clock.
    @Column(name = "session_date", nullable = false)
    private LocalDate sessionDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Gym gym;

    // Optional: I may not time a session.
    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Column
    private String notes;

    // cascade = ALL: saving the session also saves its climbs.
    // orphanRemoval = true: a climb removed from this list is deleted from the database.
    // @OrderBy("id"): climbs always come back in the order they were logged.
    @OneToMany(mappedBy = "climbSession", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Climb> climbs = new ArrayList<>();

    protected ClimbSession() {
    }

    public ClimbSession(LocalDate sessionDate, Gym gym, Integer durationMinutes, String notes) {
        this.sessionDate = sessionDate;
        this.gym = gym;
        this.durationMinutes = durationMinutes;
        this.notes = notes;
    }

    // Sets both sides of the relationship: the climb's back-pointer and this list.
    public void addClimb(Climb climb) {
        climb.setClimbSession(this);
        climbs.add(climb);
    }

    public Long getId() {
        return id;
    }

    public LocalDate getSessionDate() {
        return sessionDate;
    }

    public Gym getGym() {
        return gym;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public String getNotes() {
        return notes;
    }

    public List<Climb> getClimbs() {
        return climbs;
    }
}
