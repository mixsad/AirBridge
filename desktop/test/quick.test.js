const test = require('node:test');
const assert = require('node:assert/strict');
const https = require('node:https');
const os = require('node:os');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { once } = require('node:events');
const { QuickDrop } = require('../quick');

async function setup(t) {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'ab-test-'));
  const options = {
    dataDir: root, getSaveDir: () => root, onChange() {},
    network: () => ({address:'127.0.0.1',netmask:'255.0.0.0'})
  };
  const server = new QuickDrop(options);
  server.sameLAN = ip => ip === '127.0.0.1';
  server.discovery = () => {};
  t.after(() => { server.dispose(); fs.rmSync(root, {force:true,recursive:true}); });
  server.openPairing();
  await once(server.server,'listening');
  const key = crypto.randomBytes(32).toString('hex');
  const invitation = server.invite;
  const call = (url, body, token = key) => new Promise((resolve,reject) => {
    const req = https.request({hostname:'127.0.0.1',servername:'quick.airbridge.local',
      port:server.port, ca:server.data.cert, path:url, agent:false,
      method:body == null?'GET':'POST',headers:{Authorization:'Bearer '+token,'X-Phone-Key':key}
    },res=>{
      const chunks=[];
      res.on('data',c=>chunks.push(c));
      res.on('end',()=>resolve({code:res.statusCode, data:Buffer.concat(chunks)}));
    });
    req.on('error',reject);
    req.end(body);
  });
  assert.equal((await call('/claim?name=Main','',invitation)).code,200);
  return {server, call, invitation, root};
}
test('single-use pairing and independent authorization for each operation', async t => {
  const {server,call,invitation}=await setup(t);
  assert.equal((await call('/claim','',invitation)).code,403);
  assert.equal((await call('/next',null,invitation)).code,403);
  assert.equal((await call('/push?name=a','bad',invitation)).code,403);
  assert.equal(server.snapshot().phone,'Main');
  assert.equal(server.snapshot().qr,'');
  assert.equal(JSON.stringify(server.snapshot()).includes(server.data.phone.hash),false);
});
test('a drop wakes the phone, only receipt completes a file, cancelled offers vanish',async t=>{
  const {server,call,root}=await setup(t);
  const file=path.join(root,'example.bin');
  const original=crypto.randomBytes(200000);
  fs.writeFileSync(file,original);
  const pending=call('/next');
  server.enqueue([file,file]);
  const {id}=JSON.parse((await pending).data);
  assert.deepEqual((await call('/pull?id='+id)).data,original);
  assert.equal(server.history.length,0);
  assert.equal((await call('/receipt?id='+id+'&ok=1','')).code,200);
  assert.equal(server.history[0].status,'saved');
  const next=JSON.parse((await call('/next')).data);
  server.cancel();
  assert.equal((await call('/pull?id='+next.id)).code,404);
});
test('changed and expired offers are not sent, incoming files never overwrite',async t=>{
  const {server,call,root}=await setup(t);
  const file=path.join(root,'hello.txt');
  fs.writeFileSync(file,'a');
  server.enqueue([file]);
  fs.appendFileSync(file,'b');
  assert.equal((await call('/pull?id='+server.queue[0].id)).code,410);
  server.enqueue([file,file]);
  server.queue[0].touched-=61000;
  server.tick();
  assert.equal(server.queue.length,0);
  assert.equal((await call('/push?name=..%2Fhello.txt','c')).code,200);
  assert.equal(fs.readFileSync(file,'utf8'),'ab');
  assert.equal(fs.readFileSync(path.join(root,'hello (1).txt'),'utf8'),'c');
  assert.equal((await call('/unlink','')).code,200);
  assert.equal(server.snapshot().phone,'');
});
