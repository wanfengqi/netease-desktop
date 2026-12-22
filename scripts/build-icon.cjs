'use strict';
const { app, nativeImage } = require('electron');
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
const sizes = [16,20,24,32,40,48,64,96,128,256];

app.whenReady().then(() => {
  const image = nativeImage.createFromPath(path.join(root,'assets/icon.png'));
  const {width,height} = image.getSize();
  if (image.isEmpty() || width!==height || width<256) throw Error('图标原图需为至少 256 像素的正方形 PNG');
  const frames=sizes.map(size=>image.resize({width:size,height:size,quality:'best'}).toPNG());
  fs.writeFileSync(path.join(root,'app/public/icon.png'),frames[sizes.indexOf(128)]);
  const header=Buffer.alloc(6+16*frames.length);
  header.writeUInt16LE(1,2);
  header.writeUInt16LE(frames.length,4);
  let offset=header.length;
  frames.forEach((frame,i)=>{
    const pos=6+i*16;
    header[pos]=header[pos+1]=sizes[i]%256;
    header.writeUInt16LE(1,pos+4);
    header.writeUInt16LE(32,pos+6);
    header.writeUInt32LE(frame.length,pos+8);
    header.writeUInt32LE(offset,pos+12);
    offset+=frame.length;
  });
  fs.writeFileSync(path.join(root,'assets/icon.ico'),Buffer.concat([header,...frames]));
  app.quit();
}).catch(error=>{console.error(error);app.exit(1)});
