package mcheli.weapon;

/** Double-precision sensor geometry shared by validation and presentation. */
public final class MCH_TargetGeometry {
    private MCH_TargetGeometry() {}

    public static boolean acceptsEstimate(double dx, double dy, double dz, double ux, double uy, double uz, double range) {
        double along = dx*ux + dy*uy + dz*uz;
        double off = dx*dx + dy*dy + dz*dz - along*along;
        return Double.isFinite(along) && Double.isFinite(off) && along > 0 && along <= range && off <= 16;
    }

    public static boolean withinCone(double dx,double dy,double dz,double ux,double uy,double uz,double range,double angle,double radius) {
        double distance=Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(!Double.isFinite(distance) || distance<=0 || distance>=range) return false;
        double dot=(dx*ux+dy*uy+dz*uz)/distance;
        double margin=Math.asin(Math.min(1,Math.max(0,radius)/distance));
        return Math.acos(Math.max(-1,Math.min(1,dot))) <= Math.toRadians(angle)+margin;
    }

    /** Normalized screen coordinates; perspective division uses the real world point. */
    public static double[] project(double x, double y, double z, float[] model, float[] projection) {
        double[] eye = multiply(x,y,z,1,model);
        double[] clip = multiply(eye[0],eye[1],eye[2],eye[3],projection);
        if(!Double.isFinite(clip[3]) || clip[3] <= 0) return null;
        double nx=clip[0]/clip[3], ny=clip[1]/clip[3];
        return Double.isFinite(nx) && Double.isFinite(ny) ? new double[]{(nx+1)*0.5, (1-ny)*0.5} : null;
    }

    private static double[] multiply(double x, double y, double z, double w, float[] m) {
        return new double[]{m[0]*x+m[4]*y+m[8]*z+m[12]*w, m[1]*x+m[5]*y+m[9]*z+m[13]*w,
            m[2]*x+m[6]*y+m[10]*z+m[14]*w, m[3]*x+m[7]*y+m[11]*z+m[15]*w};
    }

    /** Inverse perspective and camera transform, retaining double precision in world offsets. */
    public static double[] unproject(double depth,boolean zeroToOne,float[] model,float[] projection) {
        return unproject(depth,zeroToOne,0,0,model,projection);
    }
    public static double[] unproject(double depth,boolean zeroToOne,double ndcX,double ndcY,float[] model,float[] projection) {
        double[] point={ndcX,ndcY,zeroToOne?depth:depth*2-1,1};
        point=inverseTransform(projection,point);
        if(point==null)return null;
        point=inverseTransform(model,point);
        if(point==null || !Double.isFinite(point[3]) || Math.abs(point[3])<1e-12)return null;
        for(int i=0;i<3;++i) { point[i]/=point[3]; if(!Double.isFinite(point[i]))return null; }
        return new double[]{point[0],point[1],point[2]};
    }

    private static double[] inverseTransform(float[] matrix,double[] vector) {
        double[][] rows=new double[4][5];
        for(int r=0;r<4;++r) { for(int c=0;c<4;++c) rows[r][c]=matrix[c*4+r]; rows[r][4]=vector[r]; }
        for(int c=0;c<4;++c) {
            int pivot=c;
            for(int r=c+1;r<4;++r)if(Math.abs(rows[r][c])>Math.abs(rows[pivot][c]))pivot=r;
            if(!Double.isFinite(rows[pivot][c]) || Math.abs(rows[pivot][c])<1e-12)return null;
            double[] swap=rows[c];rows[c]=rows[pivot];rows[pivot]=swap;
            double divisor=rows[c][c];for(int k=c;k<5;++k)rows[c][k]/=divisor;
            for(int r=0;r<4;++r)if(r!=c) { double factor=rows[r][c];for(int k=c;k<5;++k)rows[r][k]-=factor*rows[c][k]; }
        }
        return new double[]{rows[0][4],rows[1][4],rows[2][4],rows[3][4]};
    }

    /** Conservative side/behind-eye test. The ordinary far plane is deliberately excluded. */
    public static boolean outsideView(double x,double y,double z,double radius,float[] model,float[] projection) {
        double eyeX = model[0]*x + model[4]*y + model[8]*z + model[12];
        double eyeY = model[1]*x + model[5]*y + model[9]*z + model[13];
        double eyeZ = model[2]*x + model[6]*y + model[10]*z + model[14];
        double eyeW = model[3]*x + model[7]*y + model[11]*z + model[15];
        double clipW = projection[3]*eyeX + projection[7]*eyeY + projection[11]*eyeZ + projection[15]*eyeW;
        if(clipW < -radius) return true;
        for(int axis=0;axis<2;++axis) for(int sign=-1;sign<=1;sign+=2) {
            double a=projection[3]+sign*projection[axis], b=projection[7]+sign*projection[4+axis], c=projection[11]+sign*projection[8+axis];
            double clipAxis = projection[axis]*eyeX + projection[4+axis]*eyeY + projection[8+axis]*eyeZ + projection[12+axis]*eyeW;
            if(clipW+sign*clipAxis < -radius*Math.sqrt(a*a+b*b+c*c)) return true;
        }
        return false;
    }
}
