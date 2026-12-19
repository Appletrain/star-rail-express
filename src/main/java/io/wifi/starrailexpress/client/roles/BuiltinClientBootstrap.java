// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.roles;

import io.wifi.starrailexpress.api.registry.RoleClientBootstrap;
import org.agmas.noellesroles.client.rules.BuiltinViewRules;

/** The render engine may be called before the client entrypoints have finished. */
public final class BuiltinClientBootstrap implements RoleClientBootstrap {
    private static volatile RoleViewRules rules = new RoleViewRules() {};

    static RoleViewRules rules() { return rules; }

    @Override public void register(Context context) {
        rules = new BuiltinViewRules();
    }
}
