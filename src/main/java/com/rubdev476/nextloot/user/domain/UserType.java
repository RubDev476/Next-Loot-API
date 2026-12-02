package com.rubdev476.nextloot.user.domain;

/**
 * Classifies marketplace participants as individual hobbyists/small sellers or registered businesses.
 * Values match the frontend display contract and database schema constraint.
 */
public enum UserType {

    /** Individual gamer, PC builder, or micro-seller. */
    PARTICULAR,

    /** Registered store or hardware company. */
    EMPRESA
}
