'use strict';
const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),os=require('node:os'),path=require('node:path');
const {execFileSync}=require('node:child_process');
const {requireReleaseMain}=require('../scripts/check-release-main.cjs');
function fixture(t){
  const root=fs.mkdtempSync(path.join(os.tmpdir(),'office-release-main-')),cwd=path.join(root,'work');fs.mkdirSync(cwd);
  t.after(()=>fs.rmSync(root,{recursive:true,force:true}));
  const git=(...args)=>execFileSync('git',args,{cwd,encoding:'utf8',stdio:['ignore','pipe','pipe']}).trim();
  git('init','-b','main');git('config','user.name','Release test');git('config','user.email','release-test@example.invalid');
  git('commit','--allow-empty','-m','baseline');git('init','--bare',path.join(root,'remote.git'));git('remote','add','origin',path.join(root,'remote.git'));git('push','origin','main');
  return {cwd,git,check:tag=>requireReleaseMain(cwd,{tag})};
}
test('release policy accepts clean main matching the actual remote',t=>{
  const f=fixture(t);assert.equal(f.check(),f.git('rev-parse','HEAD'));
});
test('release policy rejects feature branches and detached checkouts',t=>{
  const f=fixture(t);f.git('checkout','-b','feature');assert.throws(()=>f.check(),/main branch/);f.git('checkout','--detach');assert.throws(()=>f.check(),/main branch/);
});
test('release policy rejects tracked uncommitted changes',t=>{
  const f=fixture(t);fs.writeFileSync(path.join(f.cwd,'source.txt'),'uncommitted');f.git('add','source.txt');assert.throws(()=>f.check(),/Commit tracked changes/);
});
test('release policy rejects an unpublished main commit until it is pushed',t=>{
  const f=fixture(t);f.git('commit','--allow-empty','-m','unpublished');assert.throws(()=>f.check(),/current origin\/main/);f.git('push','origin','main');assert.ok(f.check());
});
test('release policy accepts annotated tags on main and rejects off-main tags',t=>{
  const f=fixture(t);f.git('tag','-a','v1.0.15','-m','published');assert.ok(f.check('v1.0.15'));
  f.git('checkout','-b','android-candidate');f.git('commit','--allow-empty','-m','candidate');f.git('tag','android-v1.0.16');f.git('checkout','main');assert.throws(()=>f.check('android-v1.0.16'),/not included/);
  f.git('merge','--no-ff','android-candidate','-m','reviewed merge');f.git('push','origin','main');assert.ok(f.check('android-v1.0.16'));assert.throws(()=>f.check('../untrusted'),/Invalid release tag/);
});
