const net=require('node:net'),cp=require('node:child_process'),assert=require('node:assert');
const key=require('./dist/Chrome/manifest.json').key;
const id=require('node:crypto').createHash('sha256').update(Buffer.from(key,'base64')).digest('hex').slice(0,32).replace(/./g,x=>String.fromCharCode(97+parseInt(x,16)));
const origin='chrome-extension://'+id+'/';
assert.equal(require('./dist/host.json').allowed_origins[0],origin);
const sid=cp.execFileSync('whoami',['/user','/fo','csv','/nh'],{encoding:'utf8'}).match(/S-1-[0-9-]+/)[0];
const host=cp.spawn('./dist/Glide.exe',[origin],{windowsHide:true});
const timer=setTimeout(()=>{host.kill();throw Error('host timed out')},6000);
let buf=Buffer.alloc(0);
host.stdout.on('data',chunk=>{
 buf=Buffer.concat([buf,chunk]);
 if(buf.length<4||buf.length<4+buf.readUInt32LE(0))return;
 const cmd=JSON.parse(buf.subarray(4));buf=Buffer.alloc(0);
 assert.equal(cmd,7);host.stdin.write(Buffer.from([1,0,0,0,54]));
});
setTimeout(()=>{
 const pipe=net.createConnection('\\\\.\\pipe\\GlideChrome-'+sid);
 pipe.on('connect',()=>pipe.write(Buffer.from([7])));
 pipe.on('data',b=>{assert.equal(b[0],6);console.log('Native messaging OK');clearTimeout(timer);pipe.end();host.stdin.end()});
},800);
