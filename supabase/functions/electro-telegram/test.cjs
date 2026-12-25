const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict'),path=require('node:path');
const {stripTypeScriptTypes}=require('node:module');
let source=fs.readFileSync(path.join(__dirname,'index.ts'),'utf8').replace('export async function handler','async function handler').replace('import { timingSafeEqual } from "node:crypto";', '');
const box={timingSafeEqual:require("node:crypto").timingSafeEqual,console,Date,Map,TextEncoder,Uint8Array,Response,Request,URL,Blob,FormData,AbortSignal,crypto:require('node:crypto').webcrypto,Deno:{serve(){},env:{get(name){return name==="TELEGRAM_BOT_TOKEN"?"123456:test-bot-token":name==="TELEGRAM_WEBHOOK_SECRET"?"independent_random_webhook_secret_123456789":name==="TELEGRAM_OWNER_ID"?"42424242":""}}}};vm.createContext(box);vm.runInContext(stripTypeScriptTypes(source),box);const run=x=>vm.runInContext(x,box);
(async()=>{
 assert.equal(run('authorized({message:{chat:{type:"private",id:42424242},from:{id:42424242}}})'),true);
 assert.equal(run('authorized({message:{chat:{type:"group",id:42424242},from:{id:42424242}}})'),false);
 assert.equal(run('authorized({message:{chat:{type:"private",id:42424242},from:{id:123}}})'),false);
 assert.match(run('quick("/ohm 230 46")'),/5.0000 A/);
 assert.match(run('quick("/threephase 415 10 1.2")'),/Check values/);
 assert.equal((await run('handler(new Request("https://example.com",{method:"POST",body:"{}"}))')).status,403);
 assert.equal((await run('handler(new Request("https://example.com"))')).status,200);
 box.calls=[];box.fetch=async(url,options)=>{box.calls.push({url,body:options?.body});if(url.includes('api.github'))return {ok:true,json:async()=>({tag_name:'v4',body:'<test>',html_url:'https://github.com/nandurpm/electro/releases/tag/v4'})};return {json:async()=>({ok:true,result:true})}};
 await run('handle("/changelog","test")');assert.match(JSON.parse(box.calls.at(-1).body).text,/&lt;test&gt;/);
 await run('handle("📲 Download APK","test")');assert.match(JSON.parse(box.calls.at(-1).body).text,/No matching download/);
 box.calls=[];
 box.fetch=async(url)=>{box.calls.push({url});return {json:async()=>({ok:true,result:{id:1}})}};
 const headers={'x-telegram-bot-api-secret-token':'independent_random_webhook_secret_123456789'};
 box.headers=headers;
 assert.equal((await run('handler(new Request("https://example.com/verify",{method:"POST",headers,body:"{}"}))')).status,200);
 assert.ok(box.calls[0].url.includes('/bot123456:test-bot-token/getMe'));
 assert.equal((await run('handler(new Request("https://example.com/verify",{method:"POST",headers:{"x-telegram-bot-api-secret-token":"123456_test-bot-token"},body:"{}"}))')).status,403);
 box.calls=[];
 for (const command of ['/menu','/apk','/version','/source','/status','/tools','/changelog','/help']) {
   const response=await run('handler(new Request("https://example.com",{method:"POST",headers,body:JSON.stringify({message:{text:'+JSON.stringify(command)+',chat:{type:"private",id:123},from:{id:123}}})}))');
   assert.equal(response.status,200);
   assert.equal((await response.json()).ignored,true);
 }
 assert.equal(box.calls.length,0,'Unauthorized commands must never send a message or fetch GitHub');
 console.log('Webhook: authorization, calculations, escaping, routing and independent-secret checks passed.');
})().catch(e=>{console.error(e);process.exitCode=1});
