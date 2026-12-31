package com.circulation.prototype_eng.api.team;

import java.util.UUID;

/**
 * Resolves a saved machine owner's current persistent team on the authoritative server thread.
 * Consumers capture a new resolution for each planning batch; an accepted snapshot does not grant
 * permission in a later batch or replace the current machine registration.
 */
@FunctionalInterface
public interface OwnerTeamResolver {
    /**
     * Permits a worker to revalidate membership through resolve(). Read only atomically published
     * immutable team data. Implementations that query the live server must not opt in.
     */
    @FunctionalInterface
    interface Concurrent extends OwnerTeamResolver {
    }

    /**
     * Queries persistent player state, including owners who are currently offline.
     * A batch must cover every requested owner and return consistent completed membership sets.
     */
    OwnerTeamResolution resolve(UUID ownerId);
}
