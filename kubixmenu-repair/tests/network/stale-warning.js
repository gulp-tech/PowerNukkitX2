'use strict'
const {createClient}=require('./test-client');
const c=createClient({host:'127.0.0.1',port:19141,username:'StaleAckBot',offline:true,version:'1.26.60',skipPing:true,transport:'nethernet',nethernet:{networkId:1n,signalling:'lan',testHttpPort:19141},connectTimeout:20000});
const start=Date.now(), stringify=o=>JSON.stringify(o,(_,v)=>typeof v==='bigint'?String(v):v), log=(...a)=>console.log(Date.now()-start,...a), wait=ms=>new Promise(r=>setTimeout(r,ms));
let current=null, content=null, repeats=0, openings=[], responses=[], texts=[], sequence=0, handshake='simulate', retries=0, testStage='';
c.on('error',e=>{log('ERROR',e.stack);process.exitCode=1}); c.on('kick',p=>{log('KICK',stringify(p));process.exitCode=1});
c.on('container_open',p=>{
 if(p.window_id!==current){current=p.window_id; content=null;repeats=0;openings.push({id:current,at:Date.now()});}
 repeats++; retries++;
 if(handshake==='simulate'){
  if(repeats<=2)setTimeout(()=>c.write('container_close',{window_id:'none',window_type:'none',server:false}),5);
  else if(repeats===3) {setTimeout(()=>c.write('packet_violation_warning',{violation_type:-1,severity:'warning',packet_id:156,reason:'simulated'}),5);setTimeout(()=>c.write('container_close',{window_id:'none',window_type:'none',server:false}),8)}
 }
});
c.on('inventory_content',p=>{if(p.window_id===current){content=p.input;log('CONTENT',testStage,'id='+current,'slots='+content.length)}});
c.on('item_stack_response',p=>{responses.push(p);log('STACK_RESPONSE',testStage,stringify(p))});
c.on('text',p=>{texts.push(p.message); log('TEXT',testStage,p.message)});
c.on('container_close',p=>{log('CLOSE',testStage,stringify(p));if(p.server)setTimeout(()=>c.write('container_close',{window_id:p.window_id,window_type:p.window_type,server:false}),15)});
function command(s){log('COMMAND',s);c.write('command_request',{command:'/'+s,origin:{type:'player',uuid:'00000000-0000-0000-0000-000000000000',request_id:'',player_entity_id:0n},internal:false,version:'Latest'})}
async function until(fn,label,ms=10000){const end=Date.now()+ms;while(Date.now()<end){if(fn())return;await wait(10)}throw Error('TIMEOUT '+label)}
function click(slot){let item=content?.[slot];if(!item||!item.network_id)throw Error('Empty slot '+slot);sequence++;log('CLICK',testStage,'id='+current,'slot='+slot,'item='+item.network_id,'stack='+item.stack_id);c.write('item_stack_request',{requests:[{request_id:-sequence,actions:[{type_id:'take',legacy_type_id:0,count:1,source:{slot_type:{container_id:'container'},slot,stack_id:item.stack_id},destination:{slot_type:{container_id:'cursor'},slot:0,stack_id:0}}],custom_names:[],cause:'chat_public'}]})}
async function open(cmd,size){let previous=openings.length;testStage=cmd;command(cmd);await until(()=>openings.length>previous&&content?.length===size,cmd+' '+size); await until(()=>repeats>=3,cmd+' retry'); await wait(200);if(!content||content.length!==size)throw Error('bad size for '+cmd);log('OPEN_OK',cmd,size,'id='+current)}
async function close(){let id=current;log('CLIENT_CLOSE',id);c.write('container_close',{window_id:id,window_type:'container',server:false});await wait(350);current=null;content=null;repeats=0}
async function run(){
 await new Promise((resolve,reject)=>{c.once('spawn',resolve);setTimeout(()=>reject(Error('spawn timeout')),50000)});log('SPAWN');await wait(500);
 // Positive control: prove the test economy and click path actually work.
 await open('donatearmor',54);testStage='positive-control';click(12);
 await until(()=>texts.some(t=>typeof t==='string' && t.includes('Покупка') && t.includes('завершена')),'positive control purchase',5000);
 await close();texts=[];handshake='simulate';
 await open('menu',27); log('WINDOW_A_CONFIRMED_SIMULATED',current,'retries',repeats);
 handshake='silent';testStage='window-B';let old=current,n=openings.length;command('donatearmor');
 await until(()=>openings.length>n&&current!==old&&content?.length===54&&repeats>=2,'B retry');
 log('STALE_WARNING_FROM_A injected while B pending; no B-generated confirmation');
 c.write('packet_violation_warning',{violation_type:-1,severity:'warning',packet_id:156,reason:'delayed previous window'});
 await wait(250);click(12);await wait(900);await close();
 log('SCENARIO_COMPLETE',stringify({oldWindow:old,newWindow:openings[openings.length-1],responses:responses.length}));
 const charged=texts.some(t=>typeof t==='string' && t.includes('Покупка') && t.includes('завершена'));
 if(charged) { log('REGRESSION_FAIL: unconfirmed new window accepted stale warning and allowed purchase'); process.exitCode=1; }
 else log('REGRESSION_PASS: no purchase following simulated stale warning');
 c.close();await wait(500);process.exit(process.exitCode||0)
}
run().catch(e=>{log('FAILED',e.stack);c.close();setTimeout(()=>process.exit(1),500)})
