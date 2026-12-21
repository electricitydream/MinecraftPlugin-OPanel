package net.opanel.velocity_4;

import net.opanel.common.OPanelInventory;
import net.opanel.common.OPanelInventoryType;

import java.util.ArrayList;
import java.util.List;

/**
 * The proxy doesn't expose player inventories, so the panel always sees an empty one.
 */
public final class VelocityInventory implements OPanelInventory {
    @Override
    public List<OPanelItemStack> getItems(OPanelInventoryType inventoryType) {
        return new ArrayList<>();
    }

    @Override
    public void setItems(OPanelInventoryType inventoryType, List<OPanelItemStack> items) throws Exception {
        throw new UnsupportedOperationException("Velocity does not support inventory editing.");
    }

    @Override
    public void setItem(OPanelInventoryType inventoryType, OPanelItemStack item) throws Exception {
        throw new UnsupportedOperationException("Velocity does not support inventory editing.");
    }
}
