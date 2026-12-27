package com.eqomply.rbisimplify.crosswalk;

import java.time.LocalDate;

/**
 * One row of RBI's list of withdrawn circulars, with RBI's text as the page shows it (spaces collapsed).
 *
 * @param serial     RBI's S No.; in the RRA 2.0 section, which has none, the row's place in the table
 * @param refNo      the circular number; null in the RRA 2.0 section
 * @param department the department RBI names for the row; only the RRA 2.0 section gives one
 * @param url        the address the row links to, made absolute; null when the row has no link
 * @param linkId     the id in that address (NotificationUser.aspx?Id=12919 gives 12919), if any
 */
public record WithdrawnCircular(WithdrawnListSection section, Integer serial, String refNo, String title,
                                LocalDate date, String department, String url, Long linkId) {}
