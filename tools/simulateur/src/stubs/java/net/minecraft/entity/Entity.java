package net.minecraft.entity;

import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import java.util.UUID;

public class Entity {
    private static int nextId = 1;
    private int entityId = nextId++;

    public World worldObj;
    public boolean isOutsideBorder;
    public double prevPosX, prevPosY, prevPosZ, posX, posY, posZ, motionX, motionY, motionZ;
    public double lastTickPosX, lastTickPosY, lastTickPosZ;
    public float rotationYaw, rotationPitch, prevRotationYaw, prevRotationPitch;
    public boolean onGround, isCollidedHorizontally, isCollidedVertically, isCollided, isDead, isInWater, isInLava, isBurning;
    public float width = 0.6f, height = 1.8f, fallDistance;
    public int ticksExisted, hurtResistantTime;
    protected boolean isSprinting, isSneaking, isInvisible;
    public Entity ridingEntity, riddenByEntity;
    private AxisAlignedBB box = new AxisAlignedBB(0, 0, 0, 0, 0, 0);

    public Entity(World world) { worldObj = world; }

    public int getEntityId() { return entityId; }
    public void setEntityId(int id) { entityId = id; }
    public UUID getUniqueID() { return new UUID(0, entityId); }
    public String getName() { return getClass().getSimpleName(); }
    public IChatComponent getDisplayName() { return new ChatComponentText(getName()); }
    public AxisAlignedBB getEntityBoundingBox() { return box; }
    public void setEntityBoundingBox(AxisAlignedBB b) { box = b; }
    public void setPosition(double x, double y, double z) {
        posX = x; posY = y; posZ = z;
        double half = width / 2;
        box = new AxisAlignedBB(x - half, y, z - half, x + half, y + height, z + half);
    }
    public float getEyeHeight() { return height * 0.85f; }
    public Vec3 getPositionVector() { return new Vec3(posX, posY, posZ); }
    public BlockPos getPosition() { return new BlockPos(posX, posY + 0.5, posZ); }
    public Vec3 getLook(float partial) { return look(rotationPitch, rotationYaw); }
    public Vec3 getLookVec() { return look(rotationPitch, rotationYaw); }
    public Vec3 getPositionEyes(float partial) {
        return new Vec3(prevPosX + (posX - prevPosX) * partial, prevPosY + (posY - prevPosY) * partial + getEyeHeight(), prevPosZ + (posZ - prevPosZ) * partial);
    }
    public static Vec3 look(float pitch, float yaw) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }
    public float getDistanceToEntity(Entity e) { return (float) Math.sqrt(getDistanceSqToEntity(e)); }
    public double getDistanceSqToEntity(Entity e) { return getDistanceSq(e.posX, e.posY, e.posZ); }
    public double getDistanceSq(double x, double y, double z) { double a = posX - x, b = posY - y, c = posZ - z; return a * a + b * b + c * c; }
    public double getDistanceSq(BlockPos p) { return p.distanceSq(posX, posY, posZ); }
    public double getDistanceSqToCenter(BlockPos p) { return p.distanceSqToCenter(posX, posY, posZ); }
    public double getDistance(double x, double y, double z) { return Math.sqrt(getDistanceSq(x, y, z)); }
    public boolean isEntityAlive() { return !isDead; }
    public boolean isSprinting() { return isSprinting; }
    public void setSprinting(boolean b) { isSprinting = b; }
    public boolean isSneaking() { return isSneaking; }
    public void setSneaking(boolean b) { isSneaking = b; }
    public boolean isInvisible() { return isInvisible; }
    public boolean isInWater() { return isInWater; }
    public boolean isInLava() { return isInLava; }
    public boolean isBurning() { return isBurning; }
    public boolean isOnLadder() { return false; }
    public boolean isRiding() { return ridingEntity != null; }
    public boolean canBeCollidedWith() { return false; }
    public float getCollisionBorderSize() { return 0.1f; }
    public void setDead() { isDead = true; }
    public boolean isOffsetPositionInLiquid(double x, double y, double z) { return false; }
}
