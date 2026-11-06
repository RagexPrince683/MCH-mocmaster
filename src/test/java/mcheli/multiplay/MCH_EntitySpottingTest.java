package mcheli.multiplay;

import org.junit.Test;
import static org.junit.Assert.*;

public class MCH_EntitySpottingTest {
    @Test public void suspendedSpottingDoesNotAccessTheWorldOrNotifyPlayers() {
        assertFalse(MCH_Multiplay.isEntitySpottingEnabled());
        assertFalse(MCH_Multiplay.spotEntity(null, null, 0, 0, 0, 255, 400, 15, 20));
        assertFalse(MCH_Multiplay.spotEntityRadius(null, 0, 0, 0, 255, 256, 15, true));
        MCH_Multiplay.sendSpotedEntityListToSameTeam(null, 15, new int[]{123});
    }
}
