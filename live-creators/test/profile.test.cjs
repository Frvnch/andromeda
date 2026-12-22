const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {randomUUID} = require('node:crypto');
const {profileDirectory} = require('../profile.cjs');

function fixture(t) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(),'andromeda-profile-test-'));
  t.after(()=>fs.rmSync(dir,{recursive:true,force:true}));
  return dir;
}

test('different profiles and devices have independent local state', t=>{
  const root = fixture(t);
  const id = randomUUID();
  const a = profileDirectory(root,id,false);
  fs.writeFileSync(path.join(a,'marker'),'local');
  assert.equal(profileDirectory(root,id,false),a);
  for (const dir of [profileDirectory(root,randomUUID(),false),profileDirectory(fixture(t),id,false)]) {
    assert.equal(fs.existsSync(path.join(dir,'marker')),false);
  }
  assert.throws(()=>profileDirectory(root,'../Desktop',true));
});

test('preview binding cannot be reused by a second profile', t=>{
  const root = fixture(t);
  const preview = path.join(root,'Desktop');
  fs.mkdirSync(preview);
  const owner = randomUUID();
  assert.notEqual(profileDirectory(root,randomUUID(),false),preview);
  assert.equal(profileDirectory(root,owner,true),preview);
  assert.notEqual(profileDirectory(root,randomUUID(),true),preview);
  assert.equal(profileDirectory(root,owner,true),preview);
});
