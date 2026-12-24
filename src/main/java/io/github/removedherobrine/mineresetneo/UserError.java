// Copyright 2026 removedherobrine. Based on MineResetLite, see NOTICE.
// SPDX-License-Identifier: Apache-2.0

package io.github.removedherobrine.mineresetneo;

/** A mistake in what the user typed, reported to them as a phrase. */
class UserError extends Exception {
    private static final long serialVersionUID = 1L;

    private final transient Object[] args;

    /** @param args as for {@link Phrases#get} */
    UserError(String phraseKey, Object... args) {
        super(phraseKey, null, false, false);
        this.args = args;
    }

    String phraseKey() {
        return getMessage();
    }

    Object[] args() {
        return args;
    }

    /** The arguments don't fit the command, so its usage is what to tell the user. */
    static final class Usage extends UserError {
        private static final long serialVersionUID = 1L;

        Usage() {
            super("usage");
        }
    }
}
