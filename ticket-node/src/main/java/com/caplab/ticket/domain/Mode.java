package com.caplab.ticket.domain;

/**
 * CP: Her satış ana bayinin onayıyla yapılır. Ana bayiye ulaşılamazsa satış reddedilir.
 * AP: Alt bayi satışı yerelde kabul eder, sonra senkronize eder. Çakışma olabilir.
 */
public enum Mode { CP, AP }
