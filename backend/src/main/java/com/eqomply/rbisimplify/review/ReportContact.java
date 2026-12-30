package com.eqomply.rbisimplify.review;

import jakarta.persistence.*;

import java.time.LocalDate;

/**
 * How to reach the reader who sent a report, kept apart from it (DPDP Act 2023): shown to editors masked, used only to
 * reply, and deleted on {@code deleteAfter}, 90 days after the report is closed.
 */
@Entity
@Table(name = "report_contact")
public class ReportContact {
    @Id @Column(name = "report_id") public Long reportId;
    public String contact;
    @Column(name = "delete_after") public LocalDate deleteAfter;
}
