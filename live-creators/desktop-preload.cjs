const {contextBridge, ipcRenderer} = require('electron');
contextBridge.exposeInMainWorld('creatorDesktop', { onFullscreen:fn=>ipcRenderer.on('fullscreen-state',(_e,state)=>fn(state)),
  onPage:fn=>ipcRenderer.on('page',(_e,page)=>fn(page)),
  onPreferences:fn=>ipcRenderer.on('preferences',(_e,prefs)=>fn(prefs)),
  onFrameThumb:fn=>ipcRenderer.on('frame-thumb',(_e,thumb)=>fn(thumb)),
  onBack:fn=>ipcRenderer.on('back-to-live',()=>fn()),
  onChat:fn=>ipcRenderer.on('toggle-sidebar',()=>fn()),
  onReveal:fn=>ipcRenderer.on('reveal-controls',(_e,focus)=>fn(focus)),
  ...Object.fromEntries(
  ['preferences','saveLibrary','header','library','following','account','watch','stop','fullscreen','bounds','media','quality'].map(name=>[name,value=>ipcRenderer.invoke(name,value)])
 )});
