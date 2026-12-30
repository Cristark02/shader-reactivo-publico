
void main() {
    vec4 c_ = vec4(0.0);
    mainImage(c_, gl_FragCoord.xy);
    salida_ = vec4(c_.rgb, 1.0);
}
