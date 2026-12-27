// Every point retains the same coordinates on the parametric surface while
// the desktop agent changes form, including interrupted view transitions.
(() => {
  const canvas = document.getElementById('signal');
  const N = 216, M = 44, tau = 2 * Math.PI;
  const {sin, cos, min, max} = Math;
  const points = new Float32Array(N * M * 4);
  const us = Float32Array.from({length: M}, (_, j) => sin(j / M * tau));
  const vs = Float32Array.from({length: M}, (_, j) => cos(j / M * tau));
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const light = matchMedia('(prefers-color-scheme: light)');
  let width = 1, height = 1, dpr = 1;
  let tx = 0, ty = 0, mx = 0, my = 0, phase = 0, speed = 1;
  let form = 'transfer', previous, time = 0, change = 0, dragging = false, job = null;
  let progress = 0, pulseUntil = 0, last = 0;
  function painter() {
    const gl = canvas.getContext('webgl', {alpha: true, antialias: false, depth: false, premultipliedAlpha: true});
    if (!gl) {
      const ctx = canvas.getContext('2d');
      return () => {
        ctx.clearRect(0,0,width,height);
        ctx.fillStyle = light.matches ? '#2357FF' : '#43ADFF';
        for (let n = 0; n < points.length; n += 4) {
          ctx.globalAlpha = min(1,points[n+3]);
          const r = (1.15 + points[n+3]) * dpr;
          ctx.fillRect((points[n]+1)*width/2,(1-points[n+1])*height/2,r,r);
        }
      };
    }
    const program = gl.createProgram();
    function shader(type, source) {
      const s = gl.createShader(type);
      gl.shaderSource(s,source);
      gl.compileShader(s);
      gl.attachShader(program,s);
    }
    shader(gl.VERTEX_SHADER, `
      attribute vec4 particle;
      uniform float dpi;
      varying float shine;
      varying float depth;
      void main() {
        gl_Position = vec4(particle.xy, 0., 1.);
        shine = particle.w;
        depth = particle.z;
        gl_PointSize = dpi * (3.25 + 2.35 * shine + .55 * depth);
      }`);
    shader(gl.FRAGMENT_SHADER, `
      precision mediump float;
      varying float shine;
      varying float depth;
      uniform float daylight;
      void main() {
        float r = length(gl_PointCoord - vec2(.5)) * 2.;
        float disk = 1.-smoothstep(.19,.63,r);
        float aura = (1.-smoothstep(.1,1.,r)) * .3;
        float a = clamp((disk+aura)*shine,0.,1.);
        vec3 ink = mix(vec3(.06,.18,1.),vec3(.08,.72,1.),smoothstep(.36,.96,shine+.15*depth));
        ink = mix(ink,vec3(.48,.9,1.),smoothstep(.82,1.24,shine));
        ink = mix(ink,vec3(.06,.18,.92)+vec3(.02,.26,.06)*shine,daylight);
        gl_FragColor = vec4(ink*a,a);
      }`);
    gl.linkProgram(program);
    gl.useProgram(program);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    const attrib = gl.getAttribLocation(program,'particle');
    gl.vertexAttribPointer(attrib,4,gl.FLOAT,false,0,0);
    gl.enableVertexAttribArray(attrib);
    const dpi = gl.getUniformLocation(program,'dpi'), day = gl.getUniformLocation(program,'daylight');
    gl.enable(gl.BLEND);
    return () => {
      gl.viewport(0,0,width,height);
      gl.clear(gl.COLOR_BUFFER_BIT);
      gl.blendFunc(gl.ONE, light.matches ? gl.ONE_MINUS_SRC_ALPHA : gl.ONE);
      gl.uniform1f(dpi,dpr);
      gl.uniform1f(day,light.matches ? 1 : 0);
      gl.bufferData(gl.ARRAY_BUFFER,points,gl.DYNAMIC_DRAW);
      gl.drawArrays(gl.POINTS,0,N*M);
    };
  }
  let paint = painter();
  canvas.addEventListener('webglcontextlost', event => event.preventDefault());
  canvas.addEventListener('webglcontextrestored', () => { paint = painter(); });
  new ResizeObserver(() => {
    dpr = min(2,devicePixelRatio);
    width = canvas.width = Math.round(canvas.clientWidth*dpr);
    height = canvas.height = Math.round(canvas.clientHeight*dpr);
  }).observe(canvas);
  document.addEventListener('pointermove', e => {
    tx = e.clientX / innerWidth - .5;
    ty = e.clientY / innerHeight - .5;
  });
  document.addEventListener('pointerleave', () => {tx=ty=0;});
  window.signal = {
    view(name) { form = name; },
    drag(on) { dragging = on; },
    transfer(active, saved) {
      if (!job || job.id !== active?.id) progress = 0;
      job = active;
      if (saved) pulseUntil = performance.now() + 740;
    }
  };
  function frame(now) {
    requestAnimationFrame(frame);
    const calm = reduced.matches;
    const delta = now - last;
    if (document.hidden || delta < (calm ? 100 : document.hasFocus() || job ? 7 : 32)) return;
    last = now;
    const dt = min(.05,delta/1000);
    const shape = now < pulseUntil && !job ? 'complete' : dragging || job ? 'vortex' : form;
    if (previous !== shape) {
      previous = shape;
      change = now;
    }
    const fraction = job && job.size > 0 ? job.done / job.size : job?.status === 'saving' ? 1 : 0;
    progress += (fraction - progress) * (1 - Math.exp(-dt * 9));
    speed += ((job ? 1.3 + min(4.4, Math.log2(1 + (job.speed||0)/262144)*.62) : dragging ? 2.3 : 1) - speed) * dt * 6;
    time += calm ? 0 : dt * .66;
    phase += calm ? 0 : dt * speed * 1.5;
    mx += (tx-mx)*dt*6; my += (ty-my)*dt*6;
    const blend = calm || !points[3] || now-change>1050 ? 1 : 1 - Math.exp(-dt * (3 + 19 * min(1,(now-change)/620)));
    const roll = -.38 + .11*sin(time*.82) + (calm ? 0 : mx*.19);
    const cr = cos(roll), sr = sin(roll);
    const scale = min(width,height)*.81;
    let n=0;
    for (let i=0;i<N;i++) {
      const f = (i+.5)/N, a = f*tau, c=cos(a), s=sin(a);
      const twist = time + 2*a, p = cos(twist), q=sin(twist);
      const r = .71 + .07*cos(3*a-time), tube = .244 + .046*q;
      const lift = .16*sin(2*a-time)+.085*cos(3*a+time);
      const low = sin(1.5*a-1.45*time), high = cos(2*a+1.45*time);
      const shade = .49 + .17*sin(2*a-time+.84);
      const lightEdge = .11*cos(a*4 - phase);
      for(let j=0;j<M;j++,n+=4) {
        const b = j/(M-1), u=us[j], v=vs[j];
        const side = u*p-v*q, depth=u*q+v*p;
        let x,y,z,bright = shade+lightEdge+.34*max(0,depth*.84+side*.53)**2;
        if (shape === 'vortex' || shape === 'complete') {
          const filled = shape === 'complete' ? 1 : job ? progress : .18;
          const radius = .12+.83*b**1.16+.028*sin(5*a+phase+b*8);
          const angle = a + phase + 4.8*b + .095*sin(4*a+phase);
          const spin = cos(angle);
          x = radius*spin;
          y = radius*sin(angle)*.72 + (.37-.55*b);
          z = radius*sin(angle)*.55 + .28*b;
          const arc = b + .065*sin(3*a + phase + b*7)*sin(Math.PI*b);
          const hot = max(0,1-Math.abs(arc-filled)*16);
          bright = (.53+.17*b+.24*sin(5*a+phase*1.2+b*10)+.12*spin) *
            (arc<filled || !job ? 1.09 : .32) + hot*.42;
        } else if (shape === 'messages') {
          x = (f-.5)*2.27;
          y = .71*(low*(1-b)+high*b+.29*u*sin(a*1.5+.5+time))*sin(Math.PI*f);
          z = .52*v*sin(Math.PI*f);
          bright = (.21+.7*b+.16*high+lightEdge)*sin(Math.PI*f);
        } else if (shape === 'pairing') {
          const k = j < M/2 ? -1 : 1;
          const ring = .53+.137*sin(2*a+time+2*tau*b);
          x = k*.343+ring*c;
          y = .98*ring*s;
          z = k*.37*s+.142*cos(2*a+time+2*tau*b);
          bright += .2*z;
        } else if (shape === 'settings') {
          const radius = .62 + .24*side + .05*cos(8*a+time);
          x = radius*c; y = radius*s; z = .32*depth+.12*cos(8*a+time);
          bright += .12*side;
        } else {
          const radius = r + tube*side;
          x = radius*c;
          y = radius*s*.60 + (lift + .31*depth)*.8;
          z = radius*s*.8 - (lift + .31*depth)*.60;
          bright += .22*z;
        }
        const perspective = 1+.1*z;
        const px = ((cr*x-sr*y)*perspective+z*(calm?0:mx*.22))*scale/width;
        const py = -((sr*x+cr*y)*perspective+z*(calm?0:my*.28))*scale/height;
        points[n] += (px-points[n])*blend;
        points[n+1] += (py-points[n+1])*blend;
        points[n+2] += (z-points[n+2])*blend;
        points[n+3] += (max(.058,bright)-points[n+3])*blend;
      }
    }
    paint();
  }
  requestAnimationFrame(frame);
})();
