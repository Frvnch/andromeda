// The parent owns the only visible player surface. Use its inherited stdio
// pipes so no frame, keyboard event or account data travels over a socket.
const {createInterface} = require('node:readline');
const {app} = require('electron');
const managed = Boolean(process.env.ANDROMEDA_LIVE_PROFILE) || process.execPath.includes('/Contents/Helpers/Andromeda Live Creators.app/');
if (managed) {
  // Keep provider frames in logical pixels. Only the UI surface needs
  // the display's full backing resolution.
  app.commandLine.appendSwitch('force-device-scale-factor','1');
  app.dock?.hide();
}
let page='hidden', width=1100,height=680;
let host, current, fullscreen, toolbar;
let blockMouse=true, needsFullFrame=true;
let lastActivity=0;
let scale=1;
function resizeHost() {
  if (!host) return;
  needsFullFrame=true;
  host.setContentSize(width*scale,height*scale);
  host.webContents.setZoomFactor(scale);
  host.webContents.invalidate();
}
function packet(layer,x=0,y=0,w=0,h=0,bytes) {
  const header=Buffer.alloc(20);
  [layer,x,y,w,h].forEach((value,i)=>header.writeInt32BE(value,i*4));
  process.stdout.write(header);
  if (bytes) process.stdout.write(bytes);
}
function paint(win,layer) {
  // Only the Compose window may appear on screen. Account windows do not
  // use this surface and remain interactive during sign-in.
  win.on('show',()=>win.hide());
  const contents=win.webContents;
  contents.setFrameRate(layer ? 60 : 24);
  // Keep at most the latest paint per surface while the pipe drains.
  // A newer UI snapshot must also cover earlier unsent changes.
  let pending=null;
  function flush() {
    if (!pending) return;
    if (process.stdout.writableNeedDrain) {
      process.stdout.once('drain',flush);
      return;
    }
    const {image,dirty}=pending;
    pending=null;
    if (contents.isDestroyed() || page==='hidden') return;
    const rect=layer ? current().bounds : {x:width,y:height,width:width*scale,height:height*scale};
    if (!rect || (layer && current().pane!==win)) return;
    const size=image.getSize();
    if (size.width!==rect.width || size.height!==rect.height) return;
    const patch=!layer && !needsFullFrame && dirty.width*dirty.height<size.width*size.height*0.7;
    const region=patch ? dirty : rect;
    const bytes=(patch ? image.crop(dirty) : image).toBitmap({scaleFactor:1});
    if (bytes.length!==region.width*region.height*4) return;
    packet(patch ? 3 : layer,region.x,region.y,region.width,region.height,bytes);
    if (!layer) needsFullFrame=false;
  }
  contents.on('paint',(_event,dirty,image)=>{
    if (page==='hidden') return;
    if (pending) {
      const prev=pending.dirty;
      const x=Math.min(prev.x,dirty.x), y=Math.min(prev.y,dirty.y);
      pending={image,dirty:{x,y,width:Math.max(prev.x+prev.width,dirty.x+dirty.width)-x,
        height:Math.max(prev.y+prev.height,dirty.y+dirty.height)-y}};
      return;
    }
    pending={image,dirty};
    flush();
  });
}
function overlay(bar,blocked=true) {
  toolbar=bar;
  blockMouse=blocked;
  if (!bar) return packet(4);
  packet(4,bar.x,bar.y,blocked ? bar.width : -bar.width,bar.shown ? bar.height : -bar.height);
}
function inside(x,y,rect) {
  return rect && x>=rect.x && y>=rect.y && x<rect.x+rect.width && y<rect.y+rect.height;
}
// Offscreen sendInputEvent targets the wrapper, even when its cross-origin
// iframe fills the entire viewport. Forward unlocked input to that frame.
function embeddedPointer(frame,type,x,y,count) {
  if (!frame || !Number.isFinite(x) || !Number.isFinite(y)) return;
  const event={mouseMove:'mousemove',mouseDown:'mousedown',mouseUp:'mouseup',wheel:'wheel'}[type];
  if (!event) return;
  const args=JSON.stringify([event,x,y,Number(count)]);
  frame.executeJavaScript(`(([type,x,y,count])=>{
    const node=document.elementFromPoint(x,y);
    if (!node) return;
    const opts={bubbles:true,cancelable:true,composed:true,clientX:x,clientY:y,view:window};
    if (type==='wheel') {
      if (node.dispatchEvent(new WheelEvent('wheel',{...opts,deltaY:-count}))) {
        for(let el=node;el;el=el.parentElement) {
          if(el.scrollHeight>el.clientHeight && /auto|scroll/.test(getComputedStyle(el).overflowY)){
            el.scrollBy(0,-count); break;
          }
        }
      }
      return;
    }
    if (type==='mousedown') window.andromedaPressedElement=node;
    opts.buttons=window.andromedaPressedElement && type!=='mouseup'?1:0;
    opts.detail=type==='mousemove'?0:count;
    node.dispatchEvent(new PointerEvent(type.replace('mouse','pointer'),{...opts,pointerType:'mouse',isPrimary:true}));
    node.dispatchEvent(new MouseEvent(type,opts));
    if (type==='mouseup') {
      if (node===window.andromedaPressedElement) node.dispatchEvent(new MouseEvent('click',opts));
      window.andromedaPressedElement=null;
    }
  })(${args})`,type==='mouseUp').catch(()=>{});
}
function input(line) {
  const [type,a,b,c]=line.split(' ');
  if (type==='page') {
    page=a;
    needsFullFrame=true;
    if (host) {
      if (page==='hidden') current().stop();
      host.webContents.send('page',page);
      host.webContents.invalidate();
    }
    return;
  }
  if (type==='size') {
    width=Math.max(1,Math.min(8192,+a));
    height=Math.max(1,Math.min(8192,+b));
    // Match the Swing frame budget on large external displays.
    scale=Number(c)>=2 && width<=4096 && height<=4096 && width*height<=5_000_000 ? 2 : 1;
    resizeHost();
    return;
  }
  if (!host || page==='hidden') return;
  const wc=host.webContents;
  if (type==='back') return wc.send('back-to-live');
  if (type==='paste') return wc.paste();
  if (type==='key' || type==='char') {
    const keyCode=type==='char'?String.fromCharCode(+a):a;
    const modifiers=b==='true'?['shift']:[];
    if (type==='char' && !/^[a-z0-9]$/i.test(keyCode)) return wc.insertText(keyCode);
    wc.sendInputEvent({type:'keyDown',keyCode,modifiers});
    if (type==='char'||keyCode==='Space') wc.sendInputEvent({type:'char',keyCode:keyCode==='Space'?' ':keyCode,modifiers});
    wc.sendInputEvent({type:'keyUp',keyCode,modifiers});
    return;
  }
  const {pane,bounds:r}=current();
  // Wake the shared HUD without forwarding blocked motion to the provider.
  if (fullscreen && toolbar && (type==='mouseMove' || type==='activity')) {
    const now=Date.now();
    if (!toolbar.shown || now-lastActivity>=100) {
      lastActivity=now;
      wc.send('reveal-controls',false);
    }
  }
  if (type==='activity') return;
  let x=+a,y=+b,target=wc;
  if (pane && inside(x,y,r) && !(toolbar?.shown && inside(x,y,toolbar))) {
    // Consume all movement, clicks, drags and scrolling over the stream.
    // Quality commands sent directly to the provider are unaffected.
    if (blockMouse) return;
    x-=r.x; y-=r.y;
    target=pane.webContents;
    if (pane.provider!=='kick') return embeddedPointer(current().frame(),type,x,y,c);
  }
  // Electron input coordinates are pixels in the target BrowserWindow.
  // The separate video window stays at 1x.
  if (target===wc) { x*=scale; y*=scale; }
  if (type==='wheel') target.sendInputEvent({type:'mouseWheel',x,y,deltaY:+c*(target===wc?scale:1),deltaX:0,canScroll:true});
  else target.sendInputEvent({type,x,y,button:'left',clickCount:+c});
}
function waitForParent(setPrefs) {
  if (!managed) return;
  return new Promise(resolve=>{
    const lines=createInterface({input:process.stdin});
    const timeout=setTimeout(()=>app.quit(),5000);
    lines.on('close',()=>app.quit());
    process.stdout.on('error',()=>app.quit());
    lines.on('line',line=>{
      if (/^prefs (amber|crimson|violet|white|emerald|cyan) (en|fr)( [A-Za-z0-9+/=]+)?$/.test(line)) {
        clearTimeout(timeout);
        const [,accent,language,encoded]=line.split(' ');
        const liveLibrary=encoded ? JSON.parse(Buffer.from(encoded,'base64').toString('utf8')) : null;
        setPrefs({accent,language,liveLibrary});
        resolve();
      } else input(line);
    });
  });
}
module.exports={managed,waitForParent,paint,overlay,
  library(value) {
    const bytes=Buffer.from(JSON.stringify(value));
    if (bytes.length>512*1024) throw new Error('LIVE library too large');
    packet(6,bytes.length,0,0,0,bytes);
  },
  header({title, detail}) {
    const encode = value => Buffer.from(String(value ?? '').replace(/\s+/g,' ').slice(0,500));
    const a = encode(title), b = encode(detail);
    packet(5,a.length,b.length,0,0,Buffer.concat([a,b]));
  },
  options: {
    backgroundColor:'#06070b',
    show:false, frame:false, fullscreenable:false, skipTaskbar:true,
    webPreferences:{
      offscreen:true, backgroundThrottling:false,
      // Let the HTML player fill its viewport without opening a macOS Space.
      disableHtmlFullscreenWindowResize:true,
    },
  },
  attach(win,getCurrent) {
    host=win;current=getCurrent;
    resizeHost();
    paint(host,0);
    host.webContents.on('did-finish-load',()=>{
      resizeHost();
      host.webContents.send('page',page);
    });
  },
  logicalHeight:()=>height,
  clear:()=>{packet(1);overlay(null);},
  fullscreen(enabled) {
    fullscreen=enabled;
    packet(2,enabled?1:0);
    host.webContents.send('fullscreen-state',enabled);
  }
};
