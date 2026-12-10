'use strict'
// Protocol-level check that 54-slot menus are not truncated client-side:
// the client sizes a chest window from the block-entity pair at the open
// position, so both halves, their mutual pair NBT and the full bottom half
// of the content must arrive. This still is not a graphical client.
const {createClient}=require('./test-client');
const c=createClient({host:'127.0.0.1',port:19141,username:'MenuPairProbe',offline:true,version:'1.26.60',skipPing:true,transport:'nethernet',nethernet:{networkId:1n,signalling:'lan',testHttpPort:19141},connectTimeout:20000});
const start=Date.now(), stringify=o=>JSON.stringify(o,(_,v)=>typeof v==='bigint'?String(v):v), log=(...a)=>console.log(Date.now()-start,...a), wait=ms=>new Promise(r=>setTimeout(r,ms));
let current=null, content=null, repeats=0, texts=[], sequence=0;
const actors=[], blocks=[], opens=[];
function unwrap(v){while(v&&typeof v==='object'&&'value' in v&&'type' in v)v=v.value;return v}
function nbtAt(pos){return actors.filter(a=>samePos(a.pos,pos))}
function samePos(a,b){return a&&b&&a.x===b.x&&a.y===b.y&&a.z===b.z}
function posOf(p){const q=p.block_position||p.position||p.coordinates||p;return {x:q.x,y:q.y,z:q.z}}
c.on('error',e=>{log('ERROR',e.stack);process.exitCode=1}); c.on('kick',p=>{log('KICK',stringify(p));process.exitCode=1});
c.on('container_open',p=>{log('OPEN',stringify(p));if(p.window_id!==current){current=p.window_id;content=null;repeats=0}repeats++;opens.push({id:p.window_id,pos:posOf(p)});
 if(repeats<=2)setTimeout(()=>c.write('container_close',{window_id:'none',window_type:'none',server:false}),5);
  else if(repeats===3){setTimeout(()=>c.write('packet_violation_warning',{violation_type:-1,severity:'warning',packet_id:156,reason:'simulated'}),5);setTimeout(()=>c.write('container_close',{window_id:'none',window_type:'none',server:false}),8)}});
c.on('inventory_content',p=>{if(p.window_id===current){content=p.input;log('CONTENT','id='+current,'slots='+content.length)}});
c.on('block_entity_data',p=>{const pos=posOf(p);const n=unwrap(p.nbt)||{};const rec={pos,id:unwrap(n.id),pairx:unwrap(n.pairx),pairz:unwrap(n.pairz),pairlead:unwrap(n.pairlead),at:Date.now()};actors.push(rec);log('ACTOR',stringify(rec))});
c.on('update_block',p=>{const rec={pos:posOf(p),state:p.block_runtime_id??p.block_definition??p.runtime_id??p.block_state_id,flags:p.flags,at:Date.now()};blocks.push(rec);log('BLOCK',stringify(rec))});
c.on('text',p=>{texts.push(p.message)});
c.on('container_close',p=>{log('CLOSE',stringify(p));if(p.server)setTimeout(()=>c.write('container_close',{window_id:p.window_id,window_type:p.window_type,server:false}),15)});
function command(s){log('COMMAND',s);c.write('command_request',{command:'/'+s,origin:{type:'player',uuid:'00000000-0000-0000-0000-000000000000',request_id:'',player_entity_id:0n},internal:false,version:'Latest'})}
async function until(fn,label,ms=10000){const end=Date.now()+ms;while(Date.now()<end){if(fn())return;await wait(10)}throw Error('TIMEOUT '+label)}
async function close(){c.write('container_close',{window_id:current,window_type:'container',server:false});await wait(350);current=null;content=null;repeats=0}
function nonEmpty(from,to){let n=0;for(let i=from;i<=to;i++)if(content[i]&&content[i].network_id)n++;return n}
async function run(){
 await new Promise((resolve,reject)=>{c.once('spawn',resolve);setTimeout(()=>reject(Error('spawn timeout')),50000)});log('SPAWN');await wait(500);
 // 54: both halves, mutual pair NBT, open at a paired half, full bottom half.
 let a0=actors.length,b0=blocks.length,o0=opens.length;
 command('donatearmor');
 await until(()=>content&&content.length===54&&repeats>=3,'donatearmor 54');
 await wait(200);
 const chests=actors.slice(a0).filter(r=>r.id==='Chest');
 if(chests.length!==2)throw Error('expected 2 chest actors, got '+chests.length+' '+stringify(chests));
 const [A,B]=chests;
 if(!(Math.abs(A.pos.x-B.pos.x)===1&&A.pos.y===B.pos.y&&A.pos.z===B.pos.z))throw Error('halves not adjacent '+stringify([A.pos,B.pos]));
 if(!(A.pairx===B.pos.x&&A.pairz===B.pos.z&&B.pairx===A.pos.x&&B.pairz===A.pos.z))throw Error('pair NBT not mutual '+stringify([A,B]));
 if(A.pairlead===undefined||B.pairlead===undefined)throw Error('pairlead missing on a half '+stringify([A,B]));
 if(!((A.pairlead&& !B.pairlead)||(!A.pairlead&&B.pairlead)))throw Error('pairlead not exactly one true '+stringify([A,B]));
 for(const chest of [A,B]){
  const hit=blocks.slice(b0).find(r=>samePos(r.pos,chest.pos));
  if(!hit)throw Error('no UpdateBlock for '+stringify(chest.pos));
  if(hit.state===undefined)throw Error('UpdateBlock without state '+stringify(hit));
  if(!blocks.slice(b0).some(r=>samePos(r.pos,chest.pos)&&r.state===hit.state))throw Error('halves have different block states');
 }
 const openRec=opens.slice(o0).find(r=>samePos(r.pos,A.pos)||samePos(r.pos,B.pos));
 if(!openRec)throw Error('ContainerOpen not at either half '+stringify(opens.slice(o0)));
 const bottom=nonEmpty(27,53);
 if(bottom!==27)throw Error('bottom half truncated: '+bottom+'/27 non-empty slots');
 log('PAIRING_54_OK',stringify({openAt:openRec.pos,halves:[A.pos,B.pos],lead:A.pairlead?A.pos:B.pos,bottomHalfFilled:bottom}));
 await close();
 // 27: single chest, no pair tags, bottom row delivered.
 a0=actors.length;o0=opens.length;
 command('menu');
 await until(()=>content&&content.length===27&&repeats>=3,'menu 27');
 await wait(200);
 const singles=actors.slice(a0).filter(r=>r.id==='Chest');
 if(singles.length!==1)throw Error('expected 1 chest actor, got '+singles.length);
 const S=singles[0];
 if(S.pairx!==undefined||S.pairlead!==undefined)throw Error('single chest has pair tags '+stringify(S));
 if(!opens.slice(o0).some(r=>samePos(r.pos,S.pos)))throw Error('ContainerOpen not at chest '+stringify(S.pos));
 if(!(content[18]&&content[18].network_id&&content[26]&&content[26].network_id))throw Error('bottom row missing items');
 log('PAIRING_27_OK',stringify({openAt:S.pos,bottomRow:[!!content[18].network_id,!!content[26].network_id]}));
 await close();
 log('PAIRING_TESTS_COMPLETE');
 c.close();await wait(1000);process.exit(process.exitCode||0)
}
run().catch(e=>{log('FAILED',e.stack);c.close();setTimeout(()=>process.exit(1),500)})
