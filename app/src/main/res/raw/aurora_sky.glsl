precision mediump float;
varying mediump vec2 uv;
uniform vec4 uScreen;
uniform vec4 uCycle;
void main(){
    vec2 p=uv/uScreen.xy;
    float t=uCycle.x;
    float f=sin(uCycle.y+t*.097);
    vec2 a=p+vec2(.36,-.23+f*.15);
    vec2 b=p+vec2(-.31,.28);
    vec2 c=p+vec2(-.67,-.27);
    vec3 sky=vec3(.009,.031,.107)+vec3(.015,.14,.206)*exp(-2.8*dot(a,a))+
        vec3(.139,.025,.24)*exp(-3.2*dot(b,b))+vec3(.03,.034,.085)*exp(-4.8*dot(c,c));
    float r=length(p);
    sky+=vec3(.002,.025,.06)*exp(-20.*(r-.72)*(r-.72));
    gl_FragColor=vec4(sky,1.);
}
