package com.eqomply.rbisimplify.crosswalk;

import java.time.LocalDate;

/**
 * One row of a Direction's list of the circulars it repeals, in RBI's words: the circular's number, date and subject
 * (any of which RBI may leave out), its serial number in the list, and the paragraph of the Direction that names the
 * circular, when the text names it outside the list.
 */
public record RepealedCircular(Integer serial, String refNo, LocalDate date, String title, String namedInPara) {}
