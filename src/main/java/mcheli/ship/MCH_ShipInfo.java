package mcheli.ship;

import java.util.ArrayList;
import java.util.List;
import mcheli.MCH_Config;
import mcheli.MCH_MOD;
import mcheli.aircraft.MCH_BaseVehicleInfo;
import net.minecraft.item.Item;
import net.minecraftforge.client.model.IModelCustom;

public class MCH_ShipInfo extends MCH_BaseVehicleInfo {

    public MCH_ItemShip item = null;
    public List nozzles = new ArrayList();
    public List rotorList = new ArrayList();
    public List wingList = new ArrayList();
    public boolean isEnableVtol = false;
    public boolean isDefaultVtol;
    public float vtolYaw = 0.3F;
    public float vtolPitch = 0.2F;
    public boolean isEnableAutoPilot = false;
    public boolean isVariableSweepWing = false;
    public float sweepWingSpeed;
    public boolean iscarrier = false;
    public boolean preventWaterBobbing = false;
    public boolean useLodModel;
    public IModelCustom lodModel;


    public Item getItem() {
        return this.item;
    }

    public MCH_ShipInfo(String name) {
        super(name);
        this.sweepWingSpeed = super.speed;
    }

    public float getDefaultRotorSpeed() {
        return 47.94F;
    }

    private float getDefaultStepHeight() {
        return 0.6F;
    }

    public boolean haveNozzle() {
        return this.nozzles.size() > 0;
    }

    public boolean haveRotor() {
        return this.rotorList.size() > 0;
    }

    public boolean haveWing() {
        return this.wingList.size() > 0;
    }

    public float getMaxSpeed() {
        return 1.8F;
    }

    public int getDefaultMaxZoom() {
        return 8;
    }

    public String getDefaultHudName(int seatId) {
        return seatId <= 0?"plane":(seatId == 1?"plane":"gunner");
    }

    public boolean isValidData() throws Exception {
        if(this.haveHatch() && this.haveWing()) {
            this.wingList.clear();
            super.hatchList.clear();
        }

        double result = (double)super.speed;
        super.speed = (float)(result * MCH_Config.AllShipSpeed.prmDouble);
        result = (double)this.sweepWingSpeed;
        this.sweepWingSpeed = (float)(result * MCH_Config.AllShipSpeed.prmDouble);
        return super.isValidData();
    }

    public void loadItemData(String item, String data) {
        super.loadItemData(item, data);
        String[] s;
        if(directive(item, "LODModel")) {
            this.useLodModel = this.toBool(data, false);
        } else if(directiveKey(item, "addpartrotor")) {
            s = data.split("\\s*,\\s*");
            checkArguments(s, 6, 7);
            if(s.length >= 6) {
                float n = s.length >= 7?this.toFloat(s[6], -180.0F, 180.0F) / 90.0F:1.0F;
                MCH_ShipInfo.Rotor n1 = new MCH_ShipInfo.Rotor(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), n, "rotor" + this.rotorList.size());
                this.rotorList.add(n1);
            }
        } else if(directiveKey(item, "addblade")) {
            int s1 = this.rotorList.size() - 1;
            MCH_ShipInfo.Rotor n2 = this.rotorList.size() > 0?(MCH_ShipInfo.Rotor)this.rotorList.get(s1):null;
            if(n2 != null) {
                String[] n4 = data.split("\\s*,\\s*");
                checkArguments(n4, 8, 8);
                if(n4.length == 8) {
                    MCH_ShipInfo.Blade b = new MCH_ShipInfo.Blade(this.toInt(n4[0]), this.toInt(n4[1]), this.toFloat(n4[2]), this.toFloat(n4[3]), this.toFloat(n4[4]), this.toFloat(n4[5]), this.toFloat(n4[6]), this.toFloat(n4[7]), "blade" + s1);
                    n2.blades.add(b);
                }
            }
        } else {
            MCH_ShipInfo.Wing n3;
            if(directiveKey(item, "addpartwing")) {
                s = data.split("\\s*,\\s*");
                checkArguments(s, 7, 7);
                if(s.length == 7) {
                    n3 = new MCH_ShipInfo.Wing(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), "wing" + this.wingList.size());
                    this.wingList.add(n3);
                }
            } else if(directive(item, "AddPartPylon")) {
                s = data.split("\\s*,\\s*");
                checkArguments(s, 7, 7);
                if(s.length >= 7 && this.wingList.size() > 0) {
                    n3 = (MCH_ShipInfo.Wing)this.wingList.get(this.wingList.size() - 1);
                    if(n3.pylonList == null) {
                        n3.pylonList = new ArrayList();
                    }

                    MCH_ShipInfo.Pylon n6 = new MCH_ShipInfo.Pylon(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), this.toFloat(s[6]), n3.modelName + "_pylon" + n3.pylonList.size());
                    n3.pylonList.add(n6);
                }
            } else if(directiveKey(item, "addpartnozzle")) {
                s = data.split("\\s*,\\s*");
                checkArguments(s, 6, 6);
                if(s.length == 6) {
                    MCH_BaseVehicleInfo.DrawnPart n5 = new MCH_BaseVehicleInfo.DrawnPart(this.toFloat(s[0]), this.toFloat(s[1]), this.toFloat(s[2]), this.toFloat(s[3]), this.toFloat(s[4]), this.toFloat(s[5]), "nozzle" + this.nozzles.size());
                    this.nozzles.add(n5);
                }
            } else if(directiveKey(item, "variablesweepwing")) {
                this.isVariableSweepWing = this.toBool(data);
            } else if(directiveKey(item, "sweepwingspeed")) {
                this.sweepWingSpeed = this.toFloat(data, 0.0F, 5.0F);
            } else if(directiveKey(item, "enablevtol")) {
                this.isEnableVtol = this.toBool(data);
            } else if(directiveKey(item, "defaultvtol")) {
                this.isDefaultVtol = this.toBool(data);
            } else if(directiveKey(item, "vtolyaw")) {
                this.vtolYaw = this.toFloat(data, 0.0F, 1.0F);
            } else if(directiveKey(item, "vtolpitch")) {
                this.vtolPitch = this.toFloat(data, 0.01F, 1.0F);
            } else if(directiveKey(item, "enableautopilot")) {
                this.isEnableAutoPilot = this.toBool(data);
            } else if(directive(item, "PreventWaterBobbing")) {
                this.preventWaterBobbing = this.toBool(data);
            }
        }

    }

    public String getDirectoryName() {
        return "ships";
    }

    public String getKindName() {
        return "ship";
    }

    public void preReload() {
        super.preReload();
        this.nozzles.clear();
        this.rotorList.clear();
        this.wingList.clear();
        this.useLodModel = false;
    }

    public void postReload() {
        MCH_MOD.proxy.registerModelsShip(super.name, true);
    }

    public class Rotor extends MCH_BaseVehicleInfo.DrawnPart {

        public List blades = new ArrayList();
        public final float maxRotFactor;


        public Rotor(float x, float y, float z, float rx, float ry, float rz, float mrf, String model) {
            super(x, y, z, rx, ry, rz, model);
            this.maxRotFactor = mrf;
        }
    }

    public class Pylon extends MCH_BaseVehicleInfo.DrawnPart {

        public final float maxRotFactor;
        public final float maxRot;


        public Pylon(float px, float py, float pz, float rx, float ry, float rz, float mr, String name) {
            super(px, py, pz, rx, ry, rz, name);
            this.maxRot = mr;
            this.maxRotFactor = this.maxRot / 90.0F;
        }
    }

    public class Blade extends MCH_BaseVehicleInfo.DrawnPart {

        public final int numBlade;
        public final int rotBlade;


        public Blade(int num, int r, float px, float py, float pz, float rx, float ry, float rz, String name) {
            super(px, py, pz, rx, ry, rz, name);
            this.numBlade = num;
            this.rotBlade = r;
        }
    }

    public class Wing extends MCH_BaseVehicleInfo.DrawnPart {

        public final float maxRotFactor;
        public final float maxRot;
        public List pylonList;


        public Wing(float px, float py, float pz, float rx, float ry, float rz, float mr, String name) {
            super(px, py, pz, rx, ry, rz, name);
            this.maxRot = mr;
            this.maxRotFactor = this.maxRot / 90.0F;
            this.pylonList = null;
        }
    }
}
