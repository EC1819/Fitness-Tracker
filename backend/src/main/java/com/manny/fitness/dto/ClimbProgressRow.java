package com.manny.fitness.dto;

import java.time.LocalDate;

// One climbing session in the progress report. hardestSend and bestSoFar are grade numbers (VB = -1, V0 = 0),
// not labels. hardestSend is null when nothing was sent that day. bestSoFar is null until the first send ever.
public record ClimbProgressRow(LocalDate sessionDate, Integer hardestSend, Integer bestSoFar) {
}
