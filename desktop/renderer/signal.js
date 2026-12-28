// The same particles move between forms, even if a transition is interrupted.
(() => {
  const canvas = document.getElementById('signal');
  const N = 236, M = 48, tau = 2 * Math.PI;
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
        gl_PointSize = dpi * (2.85 + 2.52 * shine + .58 * depth);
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
  canvas.addEventListener('webglcontextrestored', () => { paint = painter(); schedule(); });
  function resize() {
    dpr = min(2,devicePixelRatio);
    const w = Math.round(canvas.clientWidth*dpr), h = Math.round(canvas.clientHeight*dpr);
    if (!w || !h || (width === w && height === h)) return;
    width = canvas.width = w;
    height = canvas.height = h;
    schedule();
  }
  new ResizeObserver(resize).observe(canvas);
  // Moving between displays can change the pixel ratio without a CSS resize.
  function watchPixelRatio() {
    matchMedia('(resolution: '+devicePixelRatio+'dppx)').addEventListener('change', () => {
      resize();
      watchPixelRatio();
    }, {once:true});
  }
  watchPixelRatio();
  document.addEventListener('pointermove', e => {
    tx = e.clientX / innerWidth - .5;
    ty = e.clientY / innerHeight - .5;
  });
  document.addEventListener('pointerleave', () => {tx=ty=0;});
  // Two continuous ribbons share the same particle slots as the other forms.
  const rows = M/2;
  const bands = Float32Array.from({length:rows}, (_,j) => (j/(rows-1))*2-1);
  const smooth = x => { x = max(0,min(1,x)); return x*x*(3-2*x); };
  let near = false, pointerX = 0, pointerY = 0, attention = 0;
  canvas.parentNode.addEventListener('pointermove', e => {
    const r = canvas.getBoundingClientRect();
    near = true;
    pointerX = max(-1,min(1,2*(e.clientX-r.left)/r.width-1));
    pointerY = max(-1,min(1,2*(e.clientY-r.top)/r.height-1));
  });
  canvas.parentNode.addEventListener('pointerleave', () => { near=false; });
  let leanX = 0, leanY = 0, travel = 0;
  let relay = 'unpaired', arrived = -Infinity;
  let scheduled = false;
  function schedule() {
    if (!scheduled && !document.hidden) {
      scheduled = true;
      requestAnimationFrame(frame);
    }
  }
  window.signal = {
    view(name) { form = name; schedule(); },
    drag(on) { dragging = on; schedule(); },
    listen(status) { relay = status; arrived = -Infinity; schedule(); },
    receive() { arrived = performance.now(); schedule(); },
    transfer(active, saved) {
      if (!job || job.id !== active?.id) progress = 0;
      job = active;
      if (saved && !reduced.matches) pulseUntil = performance.now() + 740;
      schedule();
    }
  };
  document.addEventListener('visibilitychange', () => { last = 0; schedule(); });
  reduced.addEventListener('change', schedule);
  light.addEventListener('change', schedule);

  // The local file link and the message stream are independent. A queued
  // drop can wait for the phone even when messages are being delivered.
  function drawSignal(now, calm, queued) {
    const live = relay === 'connected' && !queued;
    const rest = relay === 'error' && !queued;
    const seek = relay === 'connecting' || queued;
    const inbox = form === 'messages';
    const age = calm ? 2 : min(2,max(0,(now-arrived)/1000));
    const t = time, beat = sin(t*2.14);
    const amp = (rest ? .14 : seek ? .24 : live ? .42 : .34) + .02*beat + .052*attention;
    const span = queued ? .91 : rest ? 1.02 : 1.17;
    const packet = -1.38 + age*2.12;
    const tension = (live ? .32 : .50) + .21*cos(t*.82);
    const searchX = .82*sin(t*2.75);
    for (let i=0,n=0;i<N;i++) {
      const f = i/(N-1), u = 2*f-1;
      const env = sin(f*Math.PI);
      const taper = min(1,env*2.5);
      const source = live ? smooth(1-Math.abs(u-packet)*2.8) : 0;
      const touch = attention*smooth(1-Math.abs(u-leanX)*1.6);
      const theta = (inbox ? 5.65 : 4.61)*u - travel + .46*sin(t*.8+u);
      const x = u*span;
      const scan = seek ? smooth(1-Math.abs((queued ? Math.abs(u) : u)-searchX)*2.9) : 0;
      const center = .09*sin(3.04*u-t*.91)+.052*sin(5.9*u+t*1.32)+.19*leanY*touch;
      const lift = amp + .092*source + .17*scan;
      const shine = .5+.5*cos(u*5.1-t*3.6);
      for (let strand=0;strand<2;strand++) {
        const dir = strand ? -1 : 1;
        const carrier = theta + dir*tension;
        const side = cos(carrier);
        const wing = theta+.78*dir+.48*cos(2.4*u+t);
        const turn = cos(wing), roll = sin(wing);
        const mid = dir*lift*sin(carrier) + center;
        const width = (.169+.048*turn+.013*beat) * (rest ? .66 : 1);
        const depth = dir*.40*side;
        for (let j=0;j<rows;j++,n+=4) {
          const b = bands[j], edge = b*b;
          const y = env * (mid + width*(b*(.91+.49*roll) + edge*.52*turn));
          const z = env * (depth + .21*(b*turn-edge*roll));
          const glint = max(0,1-2*Math.abs(b-.76*roll));
          let bright = .37+.19*dir*side+.16*shine+.19*edge+.20*glint+.055*dir;
          bright += .20*touch + .47*source + .30*scan;
          if (rest) bright *= .8;
          project(n,x + env*.092*b*roll,y,z,bright*taper);
        }
      }
    }
  }
  // Shared projection preserves each point through interrupted morphs.
  let cr, sr, sx, sy, dx, dy, blend;
  function project(n,x,y,z,bright) {
    const perspective = 1+.085*z;
    const px = ((cr*x-sr*y)*perspective+z*dx)*sx;
    const py = -((sr*x+cr*y)*perspective+z*dy)*sy;
    points[n] += (px-points[n])*blend;
    points[n+1] += (py-points[n+1])*blend;
    points[n+2] += (z-points[n+2])*blend;
    points[n+3] += (max(0,bright)-points[n+3])*blend;
  }
  function frame(now) {
    scheduled = false;
    if (document.hidden) return;
    // Follow every presentation opportunity, including fractional intervals
    // on 144/165 Hz and variable refresh panels. Never infer Hz by rounding dt.
    const calm = reduced.matches;
    if (!calm) schedule();
    const dt = last ? min(.05,max(0,(now-last)/1000)) : 1/60;
    last = now;
    const queued = job?.status === 'waiting' && !dragging;
    let shape = form;
    if (queued) shape = 'queued';
    else if (dragging || job) shape = 'vortex';
    else if (!calm && now < pulseUntil) shape = 'complete';
    const isSignal = queued || shape === 'transfer' || shape === 'messages';
    const target = isSignal ? shape + relay : shape;
    if (previous !== target) {
      change = previous ? now : -Infinity;
      previous = target;
    }
    const fraction = job && job.size > 0 ? min(1,job.done/job.size) : job?.status === 'saving' ? 1 : 0;
    progress += (fraction-progress) * (calm ? 1 : 1-Math.exp(-dt*9));
    const follow = 1-Math.exp(-dt*6);
    const rate = 1.3 + min(4.4,Math.log2(1+(job?.speed || 0)/262144)*.62);
    const spin = job ? (job.incoming ? -rate : rate) : dragging ? 2.3 : 1;
    speed += (spin-speed)*follow;
    time += calm ? 0 : dt * .66;
    phase += calm ? 0 : dt * speed * 1.5;
    mx += (tx-mx)*follow; my += (ty-my)*follow;
    const morph = min(1,(now-change)/830);
    blend = calm || morph >= 1 ? 1 : 1 - Math.exp(-dt * (4 + 19*morph)/(1-morph));
    const roll = isSignal ? 0 : -.36 + .10*sin(time*.82) + (calm ? 0 : mx*.19);
    cr = cos(roll); sr = sin(roll);
    const scale = min(width,height)*.81;
    sx = scale/width; sy = scale/height;
    dx = calm ? 0 : mx*.22; dy = calm ? 0 : my*.28;
    attention += ((near && !calm ? 1 : 0)-attention)*follow;
    leanX += ((near && !calm ? pointerX : 0)-leanX)*follow;
    leanY += ((near && !calm ? pointerY : 0)-leanY)*follow;
    if (isSignal) {
      if (!calm) travel += dt*(queued ? .42 : relay==='connected' ? 1.21 : relay==='error' ? .31 : .68);
      dx*=.46; dy*=.4;
      drawSignal(now,calm,queued);
    } else drawTool(shape);
    paint();
  }
  function drawTool(shape) {
    const vortex = shape === 'vortex' || shape === 'complete';
    const filled = shape === 'complete' ? 1 : job ? progress : .18;
    let n=0;
    for (let i=0;i<N;i++) {
      const f = (i+.5)/N, a = f*tau, c=cos(a), s=sin(a);
      const twist = time + 2*a, p = cos(twist), q=sin(twist);
      const shade = .49 + .17*sin(2*a-time+.84);
      const lightEdge = .11*cos(a*4 - phase);
      for(let j=0;j<M;j++,n+=4) {
        const b = j/(M-1), u=us[j], v=vs[j];
        const side = u*p-v*q, depth=u*q+v*p;
        let x,y,z,bright = shade+lightEdge+.34*max(0,depth*.84+side*.53)**2;
        if (vortex) {
          const radius = .12+.83*b**1.16+.028*sin(5*a+phase+b*8);
          const angle = a + phase + 4.8*b + .095*sin(4*a+phase);
          const spin = cos(angle);
          x = radius*spin;
          const lift = radius*sin(angle);
          y = lift*.72 + (.37-.55*b);
          z = lift*.55 + .28*b;
          // Outgoing files light up from the centre, incoming from the rim.
          const ring = b + .065*sin(3*a + phase + b*7)*sin(Math.PI*b);
          const arc = job?.incoming ? 1-ring : ring;
          const hot = max(0,1-Math.abs(arc-filled)*16);
          bright = (.53+.17*b+.24*sin(5*a+phase*1.2+b*10)+.12*spin) *
            (arc<filled || !job ? 1.09 : .32) + hot*.42;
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
        }
        project(n,x,y,z,bright);
      }
    }
  }
  schedule();
})();
