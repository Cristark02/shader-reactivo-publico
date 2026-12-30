#version 300 es
precision highp float;
precision highp int;
uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec4 date;
uniform int frame;
out vec4 salida_;
#define iTime (time * speed)
#define iGlobalTime iTime
#define iResolution vec3(resolution, 1.0)
#define iMouse vec4(0.0)
#define iDate date
#define iFrame frame
#define iTimeDelta 0.0167
#line 1
