// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.widget;
import java.util.UUID;
public interface MorticianScreenCallback {
    void setSelectedPlayer(UUID uuid);
    void setSelectedDeathReason(String deathReason);
}
