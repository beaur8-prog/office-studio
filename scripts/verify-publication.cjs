'use strict';
const fs=require('node:fs/promises');
const path=require('node:path');
const assert=require('node:assert/strict');
const {root,hashFile,readLock}=require('./common.cjs');
const {selectRelease}=require('../updater/studio-updater.cjs');
async function main(){
  const lock=await readLock();
  const url='https://beaur8-prog.github.io/office-studio/';
  const expected=await fs.readFile(path.join(root,'publication/downloads-ready.md'),'utf8');
  const build=JSON.parse(await fs.readFile(path.join(root,'release',lock.version,'BUILD-win-x64.json'),'utf8'));
  const htmlResponse=await fetch(url,{signal:AbortSignal.timeout(20000)});
  assert.equal(htmlResponse.status,200);
  const html=await htmlResponse.text();
  assert.ok(html.includes(build.filename),'The rendered page must link to the installer');
  const guideResponse=await fetch(new URL('downloads-ready.md',url),{signal:AbortSignal.timeout(20000)});
  assert.equal(guideResponse.status,200);
  assert.equal(await guideResponse.text(),expected);
  assert.ok(expected.startsWith('> **자동 업데이트 안내'));
  assert.ok(expected.indexOf('> **Windows 설치 안내') > 0);
  assert.ok(expected.includes('한 번 직접 설치'));
  assert.doesNotMatch(expected, /\b(?:Mac|macOS|Linux|Apple Silicon)\b|\.deb\)|-mac(?:OS)?-/i, 'The Office Studio page must describe Windows distribution only');
  const urls=[...new Set([...expected.matchAll(/\]\((https:\/\/[^)]+)\)/g)].map(match=>match[1]))];
  const checks=[];
  for(let i=0;i<urls.length;i+=4){
    const items=await Promise.all(urls.slice(i,i+4).map(async url=>{
      const response=await fetch(url,{method:'HEAD',signal:AbortSignal.timeout(20000)});
      assert.equal(response.status,200,url);
      if(url.endsWith(build.filename))assert.equal(Number(response.headers.get('content-length')),build.bytes);
      return {url,status:response.status};
    }));checks.push(...items);
  }
  assert.equal(await hashFile(path.join(root,'release',lock.version,build.filename)),build.sha256);
  const previous=JSON.parse(await fs.readFile(path.join(root,'previous-apps-lock.json'),'utf8'));
  const updates=[];
  for(const app of lock.apps){
    const response=await fetch('https://api.github.com/repos/beaur8-prog/'+app.id+'-studio/releases/latest',{headers:{Accept:'application/vnd.github+json','User-Agent':'Office-Studio-Release-Verification'},signal:AbortSignal.timeout(20000)});
    assert.equal(response.status,200);
    const release=await response.json();
    const oldVersion=previous.apps.find(old=>old.id===app.id).version;
    const options={id:app.id,currentVersion:oldVersion,platform:'win32',arch:'x64'};
    const offered=selectRelease(release,options);
    if(oldVersion===app.version)assert.equal(offered,null,'Unchanged apps must not prompt for an update');
    else assert.ok(offered,'Existing users must be offered the new version');
    const update=offered||selectRelease(release,{...options,currentVersion:'0.0.0'});
    assert.equal(update.version,app.version);assert.equal(update.sha256,app.assets['win-x64'].sha256);assert.equal(update.bytes,app.assets['win-x64'].bytes);
    updates.push({id:app.id,version:update.version,sha256:update.sha256});
  }
  const result={url,title:'오피스 스튜디오 Windows 다운로드',warningFirst:true,bodyMatches:true,readOnly:true,links:checks,updates,installerSHA256:build.sha256};
  await fs.mkdir(path.join(root,'test-results'),{recursive:true});
  await fs.writeFile(path.join(root,'test-results/publication-verified.json'),JSON.stringify(result,null,2)+'\n');
  console.log(JSON.stringify({url:result.url,title:result.title,warningFirst:true,bodyMatches:true,readOnly:true,verifiedLinks:checks.length,verifiedUpdateFeeds:updates.length,installerSHA256:build.sha256},null,2));
}
main().catch(error=>{console.error(error.stack);process.exitCode=1;});
