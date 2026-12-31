precision mediump float;
varying mediump vec4 vLight;
void main(){
    vec2 q=gl_PointCoord*2.-1.;
    float d=dot(q,q);
    float core=1.-smoothstep(.0,.45,d);
    float glow=1.-smoothstep(.02,1.,d);
    gl_FragColor=vec4(vLight.rgb*(.86+.24*core),vLight.a*(.68*core+.38*glow));
}
