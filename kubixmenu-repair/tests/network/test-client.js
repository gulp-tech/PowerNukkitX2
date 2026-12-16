'use strict'
// HTTP signaling adapter for an isolated, offline PNX test instance only.
if (process.env.ISOLATED_OFFLINE_TEST !== '1' || !process.env.BEDROCK_PROTOCOL_DIR) {
  throw Error('Set ISOLATED_OFFLINE_TEST=1 and BEDROCK_PROTOCOL_DIR; never use with a production server')
}
const path = require('path')
const root = path.resolve(process.env.BEDROCK_PROTOCOL_DIR)
const modulePath = require.resolve(path.join(root, 'src/client'))
const exportsObject = require(modulePath)
const OriginalClient = exportsObject.Client
const jwt = require(path.join(root, 'node_modules/jsonwebtoken'))
class OfflineTestClient extends OriginalClient {
  constructor (options) {
    super(options)
    const connect = this._connect
    this._connect = sessionData => {
      const nn = this.connection.nethernet
      const token = jwt.sign({
        cpk: this.clientX509, xid: String(this.profile.xuid || '0'), xname: this.username,
        identity: this.profile.uuid, leguuid: this.profile.uuid, mid: ''
      }, this.ecdhKeyPair.privateKey, {
        algorithm: 'ES384', notBefore: 0, issuer: 'self', expiresIn: 3600,
        audience: 'api://auth-minecraft-services/multiplayer', header: { x5u: this.clientX509, typ: undefined }
      })
      nn.identity = { privateKey: this.ecdhKeyPair.privateKey, token }
      nn.signalHandler = signal => {
        if (signal.type !== 'CONNECTREQUEST') return
        // Only loopback; test server must be entered in the same network namespace.
        const url = `http://127.0.0.1:19141/v1/join/${nn.networkId}`
        if (process.env.DEBUG_SIGNAL === '1') console.log('SIGNAL_REQUEST', String(signal.data).slice(0, 4000))
        fetch(url, { method: 'POST', headers: { 'content-type': 'application/sdp' }, body: signal.data })
          .then(async response => {
            const data = await response.text()
            if (process.env.DEBUG_SIGNAL === '1') console.log('SIGNAL_RESPONSE', response.status, data)
            if (!response.ok) throw Error(`HTTP ${response.status}: ${data}`)
            nn.handleSignal({ type: 'CONNECTRESPONSE', connectionId: nn.connectionId, networkId: nn.serverNetworkId, data })
          }).catch(error => this.onConnectionError(error))
      }
      connect(sessionData)
    }
  }
}
exportsObject.Client = OfflineTestClient
module.exports = require(root)
