package mcheli.weapon;

import com.google.common.io.ByteArrayDataInput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import mcheli.MCH_Packet;
import mcheli.wrapper.W_Network;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;

/** Bounded server observations, scoped to the firing player's TestMode view. */
public final class MCH_PacketProjectileTrace extends MCH_Packet {
   public static final int ID = 268439651;
   private static final int MAX_POINTS = 96;
   private static final int MAX_REPORTS = 24;
   private static final int MAX_BOXES = 12;
   public int projectileId;
   public int dimension;
   public String weapon;
   public Vec3 spawn;
   public Vec3 direction;
   public Vec3 collision;
   public String outcome = "in flight";
   public final Deque<Vec3> points = new ArrayDeque<>();
   public final Deque<String> reports = new ArrayDeque<>();
   public final Deque<Vec3[]> boxes = new ArrayDeque<>();

   void point(Vec3 point) {
      if(!MCH_SightTrace.finite(point)
            || !points.isEmpty() && points.peekLast().squareDistanceTo(point) < 1.0E-10D) return;
      if(points.size() >= MAX_POINTS) points.removeFirst();
      points.addLast(point);
   }

   void contact(Vec3 point) {
      if(collision == null && MCH_SightTrace.finite(point)) collision = point;
      this.point(point);
   }

   void report(String line) {
      if(reports.size() >= MAX_REPORTS) reports.removeFirst();
      reports.addLast(line);
   }

   void box(Vec3[] corners) {
      if(boxes.size() == MAX_BOXES) boxes.removeFirst();
      boxes.addLast(corners);
   }

   void publish(EntityPlayerMP player) {
      MCH_PacketProjectileTrace packet = new MCH_PacketProjectileTrace();
      packet.projectileId = projectileId;
      packet.dimension = dimension;
      packet.weapon = weapon;
      packet.spawn = spawn;
      packet.direction = direction;
      packet.collision = collision;
      packet.outcome = outcome;
      packet.points.addAll(points);
      packet.reports.addAll(reports);
      packet.boxes.addAll(boxes);
      W_Network.sendToPlayer(packet, player);
   }

   @Override
   public int getMessageID() { return ID; }

   @Override
   public void readData(ByteArrayDataInput data) {
      projectileId = data.readInt();
      dimension = data.readInt();
      weapon = data.readUTF();
      spawn = readVector(data);
      direction = readVector(data);
      collision = data.readBoolean() ? readVector(data) : null;
      outcome = data.readUTF();
      int count = data.readUnsignedByte();
      if(count > MAX_POINTS) throw new IllegalArgumentException("Too many projectile trace points");
      for(int i = 0; i < count; ++i) points.addLast(readVector(data));
      count = data.readUnsignedByte();
      if(count > MAX_REPORTS) throw new IllegalArgumentException("Too many projectile trace reports");
      for(int i = 0; i < count; ++i) reports.addLast(data.readUTF());
      count = data.readUnsignedByte();
      if(count > MAX_BOXES) throw new IllegalArgumentException("Too many projectile trace boxes");
      for(int i = 0; i < count; ++i) {
         Vec3[] corners = new Vec3[8];
         for(int corner = 0; corner < corners.length; ++corner) corners[corner] = readVector(data);
         boxes.addLast(corners);
      }
   }

   @Override
   public void writeData(DataOutputStream data) {
      try {
         data.writeInt(projectileId);
         data.writeInt(dimension);
         data.writeUTF(weapon);
         writeVector(data, spawn);
         writeVector(data, direction);
         data.writeBoolean(collision != null);
         if(collision != null) writeVector(data, collision);
         data.writeUTF(outcome);
         data.writeByte(points.size());
         for(Vec3 point : points) writeVector(data, point);
         data.writeByte(reports.size());
         for(String report : reports) data.writeUTF(report);
         data.writeByte(boxes.size());
         for(Vec3[] corners : boxes) for(Vec3 corner : corners) writeVector(data, corner);
      } catch(IOException failure) {
         throw new java.io.UncheckedIOException(failure);
      }
   }

   private static Vec3 readVector(ByteArrayDataInput data) {
      Vec3 vector = Vec3.createVectorHelper(data.readDouble(), data.readDouble(), data.readDouble());
      if(!MCH_SightTrace.finite(vector)) throw new IllegalArgumentException("Invalid projectile trace vector");
      return vector;
   }

   private static void writeVector(DataOutputStream data, Vec3 vector) throws IOException {
      data.writeDouble(vector.xCoord);
      data.writeDouble(vector.yCoord);
      data.writeDouble(vector.zCoord);
   }
}
