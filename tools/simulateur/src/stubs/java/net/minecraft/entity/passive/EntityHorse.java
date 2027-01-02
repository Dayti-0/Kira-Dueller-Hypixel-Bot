package net.minecraft.entity.passive;

import net.minecraft.entity.EntityLiving;
import net.minecraft.world.World;

public class EntityHorse extends EntityLiving {
    /** Ce que le serveur en dit à l'écran. */
    public boolean tame, saddled;

    public EntityHorse(World world) { super(world); width = 1.4f; height = 1.6f; }
    public boolean isTame() { return tame; }
    public boolean isHorseSaddled() { return saddled; }
    public boolean isAdultHorse() { return true; }
}
