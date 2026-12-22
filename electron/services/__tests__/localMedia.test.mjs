import {it,expect} from 'vitest';
import {mkdtemp,writeFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createRequire} from 'node:module';
const {audioResponse}=createRequire(import.meta.url)('../localMedia.cjs');

it('serves seekable local audio including suffix, open-ended and invalid ranges',async()=>{
  const dir=await mkdtemp(join(tmpdir(),'tide-range-'));
  const file=join(dir,'track.flac');
  try{
    await writeFile(file,'0123456789');
    for(const [range,status,body,span] of [
      ['',200,'0123456789',null],
      ['bytes=0-',206,'0123456789','bytes 0-9/10'],
      ['bytes=3-6',206,'3456','bytes 3-6/10'],
      ['bytes=-3',206,'789','bytes 7-9/10'],
      ['bytes=8-99',206,'89','bytes 8-9/10'],
      ['bytes=10-',416,'','bytes */10'],
      ['bytes=7-1',416,'','bytes */10'],
    ]) {
      const response=await audioResponse(file,range);
      expect(response.status).toBe(status);
      expect(response.headers.get('content-range')).toBe(span);
      expect(response.headers.get('accept-ranges')).toBe('bytes');
      expect(response.headers.get('content-length')).toBe(String(body.length));
      expect(await response.text()).toBe(body);
    }
  }finally{await rm(file,{force:true});await rm(dir,{recursive:true,force:true})}
});
