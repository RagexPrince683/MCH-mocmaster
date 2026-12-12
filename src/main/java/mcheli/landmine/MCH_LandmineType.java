package mcheli.landmine;

enum MCH_LandmineType {
    // Model half-width, half-depth and height are in blocks. All gameplay defaults are fictional.
    PFM_1S("pfm_1s", .21F, .11F, .055F, false, 20, .23F, .14F, 1.3F, 0, .12F),
    PMN_4("pmn_4", .14F, .14F, .105F, false, 35, .28F, .16F, 1.8F, 0, .14F),
    M67("m67", .15F, .14F, .14F, false, 45, .40F, .24F, 1.7F, 0, .25F),
    POM_2("pom_2", .34F, .33F, .32F, false, 65, .50F, .28F, 2.2F, 0, .33F),
    S_MINE_35("s_mine_35", .15F, .15F, .39F, false, 55, .31F, .35F, 2.6F, 0, .65F),
    PTM_1("ptm_1", .19F, .37F, .135F, true, 30, .38F, .40F, 3.8F, 0, .16F),
    M70("m70", .19F, .19F, .167F, true, 50, .33F, .47F, 5.0F, 0, .18F),
    AT2("at2", .32F, .32F, .38F, true, 60, .50F, .68F, 4.6F, 0, .36F),
    TM_62M("tm_62m", .32F, .32F, .15F, true, 90, .46F, .43F, 6.4F, 2.0F, .17F),
    TELLERMINE_43("tellermine_43", .32F, .31F, .18F, true, 35, .31F, .29F, 5.5F, 1.1F, .19F);

    final String registryName;
    final float halfWidth, halfDepth, height;
    final boolean antiTank;
    final int armTicks;
    final float triggerRadius, triggerHeight, blast, terrainBlast, burstHeight;

    MCH_LandmineType(String name, float halfWidth, float halfDepth, float height, boolean antiTank, int armTicks,
                     float triggerRadius, float triggerHeight, float blast, float terrainBlast, float burstHeight) {
        this.registryName = "mine_" + name;
        this.halfWidth = halfWidth;
        this.halfDepth = halfDepth;
        this.height = height;
        this.antiTank = antiTank;
        this.armTicks = armTicks;
        this.triggerRadius = triggerRadius;
        this.triggerHeight = triggerHeight;
        this.blast = blast;
        this.terrainBlast = terrainBlast;
        this.burstHeight = burstHeight;
    }
}
