// Passes when the player first joins limbo and is later moved to the backend without disconnecting.
const mc = require('minecraft-protocol')
const [username, command] = process.argv.slice(2)
const started = Date.now()
const log = (...a) => console.log(`[${((Date.now() - started) / 1000).toFixed(1)}s]`, ...a)
const done = (code, why) => { log(code ? 'FAIL' : 'PASS', why); process.exit(code) }
const client = mc.createClient({ host: '127.0.0.1', port: 25699, username, auth: 'offline', version: '26.1' })
const worlds = []
let notices = 0
client.on('login', (p) => {
  const world = p.worldState.name
  worlds.push(world)
  log('joined', world)
  if (world.includes('end') && command) setTimeout(() => client.chat(command), 1000)
  if (world.includes('overworld')) {
    done(worlds[0].includes('end') ? 0 : 1, `worlds=${worlds.join(' -> ')} notices=${notices}`)
  }
})
client.on('action_bar', (p) => { if (notices++ === 0) log('action bar', JSON.stringify(p.text)) })
client.on('kick_disconnect', (p) => done(1, 'kicked ' + JSON.stringify(p.reason)))
client.on('disconnect', (p) => done(1, 'disconnected ' + JSON.stringify(p.reason)))
client.on('end', (r) => done(1, 'connection ended: ' + r))
client.on('error', (e) => done(1, 'error: ' + e.message))
setTimeout(() => done(1, `timeout, worlds=${worlds.join(' -> ')}`), 150000)
