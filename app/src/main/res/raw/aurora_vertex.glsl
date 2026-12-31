precision highp float;
// x,y index a parameterised surface. z selects a population, w is deterministic jitter.
attribute vec4 aPoint;
uniform vec4 uMind;
uniform vec4 uVoice;
uniform vec4 uScreen;
uniform vec4 uCycle;
varying mediump vec4 vLight;
const float PI=3.14159265;
const float TAU=6.28318531;
mat2 turn(float k){float c=cos(k),s=sin(k);return mat2(c,s,-s,c);}
void main(){
    float t=uCycle.x;
    float seed=uCycle.y;
    float a=aPoint.x*TAU;
    float v=aPoint.y;
    float group=aPoint.z;
    float j=aPoint.w;
    float twist=uMind.w;
    float listen=uVoice.x;
    float speech=uVoice.w;
    float depth=uMind.x;
    float orbit=uMind.y;
    float colour=uMind.z;
    float inflect=uVoice.y;
    float evidence=uVoice.z;
    float pulse=sin(t*.35+seed);
    float ph=seed*.35+sin(seed*.7)*.8;
    float glitter=pow(j,16.0);
    vec3 p;
    float weight=1.0;
    float size=1.0;
    vec3 light;
    if(group<.72){
        // An asymmetric shell with a moving caustic and independent circulation about three axes.
        float y=v*2.0-1.0;
        float lat=asin(clamp(y,-.99999,.99999));
        float f=cos(lat);
        float fluted=sin(a*3.0+lat*3.0+t*.47+ph)*(.09+.13*inflect)
                    +sin(a*2.0-lat*4.0-t*.31-seed)*(.06+.12*orbit)
                    +sin(a*5.0+lat*6.0+t*.38+ph)*.053;
        float ripples=sin(13.0*lat+4.0*cos(a*2.0+t*.23)+4.0*sin(a*3.0+ph+t*.2));
        float crest=1.0-abs(ripples);
        float r=.53+.11*depth+.018*pulse+f*fluted+.022*ripples*listen;
        r+=(j-.5)*(.018+.038*pow(abs(ripples),3.0));
        float longitude=a+(.65+.52*twist)*sin(lat*2.6+sin(a*2.0-t*.2)*.42+ph*.35)+t*.105;
        p=vec3(r*cos(longitude)*f,y*(.59+depth*.12)+.105*f*sin(2.0*a+ph+t*.5),r*f*sin(longitude));
        p.y+=.047*sin(a*3.0+t*.74)*f*f;
        p.xz=turn(.42*sin(t*.23+ph)+.14)*p.xz;
        p.yz=turn(.42+.3*sin(t*.16+seed))*p.yz;
        p.xy=turn(-.53+sin(t*.13)*.21+ph*.11)*p.xy;
        float hue=.49+.41*sin(longitude+1.25*lat+ph*.36+t*.22)+.13*sin(lat*6.0+a*2.0+ph);
        vec3 marine=mix(vec3(.018,.24,.99),vec3(.018,1.,.91),smoothstep(.0,.56,hue));
        light=mix(marine,vec3(.64,.075,1.0),smoothstep(.46,.83,hue));
        light=mix(light,vec3(1.,.12,.52),smoothstep(.83,.99,hue));
        light=mix(light,vec3(1.,.67,.16),.8*pow(max(0.,sin(a*1.6+lat*2.+ph)),14.)*colour);
        float strand=pow(crest,4.);
        weight=(.30+strand*.87+.32*glitter)*(.80+evidence*.20);
        size=1.42+.38*strand+glitter*1.24;
    }else if(group<.885){
        // Silk-like ribbons. Each band is a family of adjacent flow lines.
        float k=floor(v*6.);
        float strip=fract(v*6.)-.5;
        float b=ph+k*1.047+.16*t;
        float w=a+t*(.085+.014*k)+b*.21;
        float r=.56+.22*orbit+.11*sin(3.*w+b*2.0+t*.28)+.036*cos(6.*w+ph);
        p=vec3(r*cos(w),r*sin(w),.31*sin(w*2.+ph+k*.65)+.09*cos(4.*w+t*.35));
        p.z+=strip*(.025+.20*(1.-colour)+.06*sin(w*3.+b));
        p.yz=turn(.55+sin(b+t*.12)*.68+twist*.45)*p.yz;
        p.xy=turn(b*.67-t*.11)*p.xy;
        p*=.92+.055*strip+.018*j;
        light=k<1.?vec3(1.,.50,.10):k<2.?vec3(.05,.94,1.):k<3.?vec3(1.,.11,.57):
              k<4.?vec3(.43,.22,1.):k<5.?vec3(.05,1.,.7):vec3(.3,.58,1.);
        weight=(.44+.38*glitter+.36*pow(1.-abs(strip),3.))*(.58+.40*sin(w*2.+t*.67+k));
        size=1.32+glitter*1.2;
    }else if(group<.959){
        float angle=a+t*.038;
        float k=floor(3.0*v);
        float radius=.805+.059*k+.027*(j-.5)+speech*.034;
        p=vec3(cos(angle),sin(angle),0.)*radius;
        p.yz=turn(.38+.53*k+.16*pulse)*p.yz;
        p.xy=turn(.32+k*.71+ph*.2+t*.069)*p.xy;
        light=mix(vec3(.1,.64,1.),vec3(1.,.79,.46),step(.964,j));
        size=.92+glitter*2.15;
        weight=.25+glitter*.59;
    }else{
        float radius=.18+1.42*pow(v,.68);
        p=vec3(radius*cos(a+t*.02),radius*sin(a+t*.02),.09*(j-.5));
        light=mix(vec3(.44,.64,1.),vec3(1.,.74,.52),j);
        size=.9+2.15*glitter;
        weight=.11+.52*glitter*(.7+.3*sin(a*71.+t*.96));
    }
    float perspective=1./(1.0-.21*p.z);
    float brightness=clamp(.64+.57*p.z,.24,1.);
    gl_Position=vec4(p.xy*uScreen.xy*perspective,-p.z*.47,1.);
    gl_PointSize=clamp(size*uScreen.z*perspective,1.15,10.);
    vLight=vec4(light,weight*brightness*uScreen.w);
}
