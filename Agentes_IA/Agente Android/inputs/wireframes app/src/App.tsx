import { useState, type ReactNode } from "react"

type MainTab = "map" | "activity" | "sensor" | "learn" | "profile"
type View = MainTab | "detail" | "auth"
type IconName = "map" | "activity" | "bluetooth" | "learn" | "user" | "location" | "clock" | "chevron" | "back" | "refresh" | "check" | "sensor" | "route" | "wind" | "shield" | "bell" | "lock" | "fingerprint" | "eye" | "alert" | "leaf" | "settings" | "logout"

const paths: Record<IconName, ReactNode> = {
  map: (
    <>
      <path d="m3 6 5-3 8 3 5-3v15l-5 3-8-3-5 3Z" />
      <path d="M8 3v15M16 6v15" />
    </>
  ),
  activity: (
    <>
      <path d="M4 19V9M10 19V5M16 19v-7M22 19V3" />
      <path d="M2 19h22" />
    </>
  ),
  bluetooth: (
    <>
      <path d="m7 7 10 10-5 5V2l5 5L7 17" />
    </>
  ),
  learn: (
    <>
      <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20V4H6.5A2.5 2.5 0 0 0 4 6.5Z" />
      <path d="M4 6.5v13M8 8h8" />
    </>
  ),
  user: (
    <>
      <circle cx="12" cy="8" r="4" />
      <path d="M4 21a8 8 0 0 1 16 0" />
    </>
  ),
  location: (
    <>
      <path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z" />
      <circle cx="12" cy="10" r="2.5" />
    </>
  ),
  clock: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5l3 2" />
    </>
  ),
  chevron: <path d="m9 18 6-6-6-6" />,
  back: (
    <>
      <path d="m15 18-6-6 6-6" />
      <path d="M9 12h11" />
    </>
  ),
  refresh: (
    <>
      <path d="M20 7h-5V2" />
      <path d="M20 7a8 8 0 1 0 1 8" />
    </>
  ),
  check: <path d="m5 12 4 4L19 6" />,
  sensor: (
    <>
      <rect x="5" y="3" width="14" height="18" rx="3" />
      <circle cx="12" cy="14" r="3" />
      <path d="M9 7h6" />
    </>
  ),
  route: (
    <>
      <circle cx="6" cy="18" r="2" />
      <circle cx="18" cy="6" r="2" />
      <path d="M8 18h2a2 2 0 0 0 2-2V8a2 2 0 0 1 2-2h2" />
    </>
  ),
  wind: (
    <>
      <path d="M3 8h10a3 3 0 1 0-3-3" />
      <path d="M3 12h15a3 3 0 1 1-3 3" />
      <path d="M3 16h6" />
    </>
  ),
  shield: (
    <>
      <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z" />
      <path d="m9 12 2 2 4-5" />
    </>
  ),
  bell: (
    <>
      <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9" />
      <path d="M10 21h4" />
    </>
  ),
  lock: (
    <>
      <rect x="4" y="10" width="16" height="11" rx="2" />
      <path d="M8 10V7a4 4 0 0 1 8 0v3" />
    </>
  ),
  fingerprint: (
    <>
      <path d="M12 11a2 2 0 0 1 2 2c0 4-1 6-2 8" />
      <path d="M8 13a4 4 0 0 1 8 0c0 3-.5 5-1.5 7" />
      <path d="M5 13a7 7 0 0 1 14 0c0 2 0 4-1 6" />
      <path d="M9 18c.5-1.5 1-3 1-5a2 2 0 0 1 2-2" />
    </>
  ),
  eye: (
    <>
      <path d="M2 12s4-6 10-6 10 6 10 6-4 6-10 6S2 12 2 12Z" />
      <circle cx="12" cy="12" r="2.5" />
    </>
  ),
  alert: (
    <>
      <path d="M12 3 2 21h20Z" />
      <path d="M12 9v5M12 18h.01" />
    </>
  ),
  leaf: (
    <>
      <path d="M20 4C10 4 4 8 4 15c0 3 2 5 5 5 7 0 11-6 11-16Z" />
      <path d="M5 20c3-5 7-8 12-11" />
    </>
  ),
  settings: (
    <>
      <circle cx="12" cy="12" r="3" />
      <path d="M19.4 15a1.7 1.7 0 0 0 .3 1.9l.1.1-2.8 2.8-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.6v.2h-4V21a1.7 1.7 0 0 0-1-1.6 1.7 1.7 0 0 0-1.9.3l-.1.1L4.2 17l.1-.1a1.7 1.7 0 0 0 .3-1.9A1.7 1.7 0 0 0 3 14H2.8v-4H3a1.7 1.7 0 0 0 1.6-1 1.7 1.7 0 0 0-.3-1.9L4.2 7 7 4.2l.1.1a1.7 1.7 0 0 0 1.9.3A1.7 1.7 0 0 0 10 3V2.8h4V3a1.7 1.7 0 0 0 1 1.6 1.7 1.7 0 0 0 1.9-.3l.1-.1L19.8 7l-.1.1a1.7 1.7 0 0 0-.3 1.9 1.7 1.7 0 0 0 1.6 1h.2v4H21a1.7 1.7 0 0 0-1.6 1Z" />
    </>
  ),
  logout: (
    <>
      <path d="M10 17l5-5-5-5M15 12H3" />
      <path d="M14 4h5a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-5" />
    </>
  ),
}

function Icon({
  name,
  size = 22,
  className = "",
}: {
  name: IconName
  size?: number
  className?: string
}) {
  return (
    <svg
      className={className}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.9"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {paths[name]}
    </svg>
  )
}

function Heading({
  children,
  className = "",
}: {
  children: ReactNode
  className?: string
}) {
  return <div className={`heading ${className}`}>{children}</div>
}

function Button({
  children,
  onClick,
  variant = "primary",
  icon,
  type = "button",
  disabled = false,
}: {
  children: ReactNode
  onClick?: () => void
  variant?: "primary" | "secondary" | "ghost" | "danger"
  icon?: IconName
  type?: "button" | "submit"
  disabled?: boolean
}) {
  return (
    <button
      type={type}
      disabled={disabled}
      onClick={onClick}
      className={`button button-${variant}`}
    >
      {icon && <Icon name={icon} size={19} />}
      {children}
    </button>
  )
}

function Card({
  children,
  className = "",
  onClick,
}: {
  children: ReactNode
  className?: string
  onClick?: () => void
}) {
  return (
    <div
      className={`card ${onClick ? "card-clickable" : ""} ${className}`}
      onClick={onClick}
      role={onClick ? "button" : undefined}
      tabIndex={onClick ? 0 : undefined}
    >
      {children}
    </div>
  )
}

function StatusBar() {
  return (
    <div className="status-bar">
      <span>9:41</span>
      <div className="status-icons">
        <span>▮▮▮</span>
        <span>⌁</span>
        <span className="battery" />
      </div>
    </div>
  )
}

function AppHeader({
  title,
  subtitle,
  back,
  action,
}: {
  title: string
  subtitle?: string
  back?: () => void
  action?: ReactNode
}) {
  return (
    <div className="app-header">
      {back && (
        <button className="icon-button" onClick={back} aria-label="Volver">
          <Icon name="back" />
        </button>
      )}
      <div className="app-header-copy">
        <Heading className="title">{title}</Heading>
        {subtitle && <div className="subtitle">{subtitle}</div>}
      </div>
      {action && <div className="header-action">{action}</div>}
    </div>
  )
}

function Pill({
  children,
  tone = "neutral",
}: {
  children: ReactNode
  tone?: "good" | "moderate" | "bad" | "blue" | "neutral"
}) {
  return <span className={`pill pill-${tone}`}>{children}</span>
}

function BottomNav({
  active,
  onChange,
}: {
  active: MainTab
  onChange: (tab: MainTab) => void
}) {
  const items: { id: MainTab label: string icon: IconName }[] = [
    { id: "map", label: "Mapa", icon: "map" },
    { id: "sensor", label: "Sensor", icon: "bluetooth" },
    { id: "profile", label: "Perfil", icon: "user" },
  ]
  return (
    <nav className="bottom-nav" aria-label="Navegación principal">
      {items.map((item) => (
        <button
          key={item.id}
          className={`nav-item ${active === item.id ? "active" : ""}`}
          onClick={() => onChange(item.id)}
        >
          <Icon name={item.icon} size={21} />
          <span>{item.label}</span>
          {active === item.id && <i />}
        </button>
      ))}
    </nav>
  )
}

function MapScreen({ openDetail }: { openDetail: () => void }) {
  return (
    <div className="screen map-screen">
      <div className="map-top">
        <div>
          <div className="eyebrow">Calidad del aire</div>
          <Heading className="hero-title">Madrid respira</Heading>
        </div>
        <button className="avatar-button" aria-label="Abrir perfil">
          MC
        </button>
      </div>
      <div
        className="map-canvas"
        aria-label="Mapa ilustrativo de calidad del aire"
      >
        <svg
          className="map-art"
          viewBox="0 0 420 440"
          preserveAspectRatio="none"
        >
          <rect width="420" height="440" fill="#eaf1ef" />
          <g className="map-blocks">
            <path d="M-10 48 85 18l68 50-20 75-98 8Z" />
            <path d="m165-10 99 25 7 90-92 32-38-69Z" />
            <path d="m291 2 145 37-12 89-142-23Z" />
            <path d="M-20 172 98 150l38 80-72 58-84-25Z" />
            <path d="m151 144 118-26 35 89-75 60-96-40Z" />
            <path d="m308 125 124 12 5 111-103 6-29-50Z" />
            <path d="M-8 297 67 285l85 49-18 112H-5Z" />
            <path d="m166 276 72-5 67 78-33 96-123-11Z" />
            <path d="m320 267 111 5 1 174-142-3 15-90Z" />
          </g>
          <g className="map-roads">
            <path d="M-10 106c90 37 133-26 216 20s125 16 228-4" />
            <path d="M27-5c17 88 59 140 119 196s50 162 39 255" />
            <path d="M277-6c-17 76-9 165 31 221s31 139 8 230" />
            <path d="M-3 253c96-4 147 22 225 9s126-3 211 59" />
            <path d="M91 0c40 86 97 109 173 128s112 75 170 104" />
          </g>
          <g className="map-minor">
            <path d="M14 197 401 74M59 415 378 189M2 339 382 409M128 2 37 433M389 0 211 442" />
          </g>
        </svg>
        <div className="search-chip">
          <Icon name="location" size={18} />
          <span>Madrid, Centro</span>
          <Icon name="chevron" size={17} />
        </div>
        <button
          className="map-pin pin-good"
          onClick={openDetail}
          aria-label="Abrir datos de Plaza de España"
        >
          <span>32</span>
          <small>Buena</small>
        </button>
        <button
          className="map-pin pin-moderate"
          aria-label="Zona con calidad moderada"
        >
          <span>57</span>
          <small>Moderada</small>
        </button>
        <button className="map-pin pin-bad" aria-label="Zona con calidad mala">
          <span>81</span>
          <small>Mala</small>
        </button>
        <div className="user-location">
          <span />
        </div>
        <button className="locate-button" aria-label="Centrar en mi ubicación">
          <Icon name="location" size={21} />
        </button>
        <div className="map-legend">
          <div>
            <i className="dot good" />
            Buena
          </div>
          <div>
            <i className="dot moderate" />
            Moderada
          </div>
          <div>
            <i className="dot bad" />
            Mala
          </div>
        </div>
      </div>
      <div className="map-sheet">
        <div className="sheet-handle" />
        <div className="sheet-heading">
          <div>
            <div className="eyebrow">Cerca de ti</div>
            <Heading className="section-title">Plaza de España</Heading>
          </div>
          <Pill tone="good">
            <Icon name="check" size={14} /> Buena
          </Pill>
        </div>
        <div className="pollutant-row">
          <div>
            <span>PM₂.₅</span>
            <strong>12</strong>
            <small>µg/m³</small>
          </div>
          <div>
            <span>NO₂</span>
            <strong>24</strong>
            <small>µg/m³</small>
          </div>
          <div>
            <span>O₃</span>
            <strong>41</strong>
            <small>µg/m³</small>
          </div>
        </div>
        <div className="updated">
          <Icon name="clock" size={14} /> Datos de ejemplo · Actualizado hoy,
          10:32
        </div>
        <Button onClick={openDetail} variant="secondary">
          Ver información detallada <Icon name="chevron" size={18} />
        </Button>
      </div>
    </div>
  )
}

function DetailScreen({ back }: { back: () => void }) {
  return (
    <div className="screen scroll-screen">
      <AppHeader
        title="Detalle de la zona"
        subtitle="Plaza de España · Madrid"
        back={back}
        action={
          <button className="icon-button">
            <Icon name="refresh" size={20} />
          </button>
        }
      />
      <main className="content">
        <Card className="quality-card">
          <div className="quality-score">
            <div className="score-ring">
              <span>32</span>
              <small>ICA</small>
            </div>
            <div>
              <Pill tone="good">
                <Icon name="check" size={14} /> Calidad buena
              </Pill>
              <Heading className="card-title">
                Puedes disfrutar del exterior
              </Heading>
              <div className="body-copy">
                Los niveles estimados se encuentran dentro de los valores
                habituales.
              </div>
            </div>
          </div>
          <div className="example-note">
            <Icon name="alert" size={15} /> Datos ficticios para demostración
          </div>
        </Card>
        <div className="section-heading">
          <Heading className="section-title">Contaminantes medidos</Heading>
          <span>3 disponibles</span>
        </div>
        <div className="metric-grid">
          <Card>
            <div className="metric-top">
              <span>PM₂.₅</span>
              <Pill tone="good">Bajo</Pill>
            </div>
            <strong>
              12 <small>µg/m³</small>
            </strong>
            <div className="meter">
              <i style={{ width: "28%" }} />
            </div>
            <small>Partículas finas</small>
          </Card>
          <Card>
            <div className="metric-top">
              <span>NO₂</span>
              <Pill tone="good">Bajo</Pill>
            </div>
            <strong>
              24 <small>µg/m³</small>
            </strong>
            <div className="meter">
              <i style={{ width: "42%" }} />
            </div>
            <small>Dióxido de nitrógeno</small>
          </Card>
          <Card>
            <div className="metric-top">
              <span>O₃</span>
              <Pill tone="moderate">Medio</Pill>
            </div>
            <strong>
              41 <small>µg/m³</small>
            </strong>
            <div className="meter moderate-meter">
              <i style={{ width: "58%" }} />
            </div>
            <small>Ozono troposférico</small>
          </Card>
        </div>
        <div className="section-heading">
          <Heading className="section-title">Evolución de hoy</Heading>
          <div className="range-switch">
            <span className="selected">24 h</span>
            <span>7 d</span>
          </div>
        </div>
        <Card className="chart-card">
          <div className="chart-legend">
            <span>
              <i className="dot blue" /> ICA estimado
            </span>
            <strong>−8%</strong>
          </div>
          <svg className="line-chart" viewBox="0 0 360 130">
            <g>
              <path d="M12 22H348M12 64H348M12 106H348" />
            </g>
            <path
              className="area"
              d="M12 91 C45 78,67 91,96 65 S150 42,181 57 S235 76,268 47 S318 29,348 39 V112H12Z"
            />
            <path
              className="line"
              d="M12 91 C45 78,67 91,96 65 S150 42,181 57 S235 76,268 47 S318 29,348 39"
            />
            <circle cx="268" cy="47" r="4" />
          </svg>
          <div className="chart-labels">
            <span>00 h</span>
            <span>06 h</span>
            <span>12 h</span>
            <span>18 h</span>
            <span>Ahora</span>
          </div>
        </Card>
        <Card className="info-card">
          <div className="info-icon">
            <Icon name="leaf" />
          </div>
          <div>
            <Heading className="card-title">¿Qué significa?</Heading>
            <div className="body-copy">
              La calidad es favorable para la mayoría. Las personas
              especialmente sensibles pueden consultar su plan de salud
              habitual.
            </div>
          </div>
        </Card>
      </main>
    </div>
  )
}

function Field({
  label,
  placeholder,
  password = false,
}: {
  label: string
  placeholder: string
  password?: boolean
}) {
  const [visible, setVisible] = useState(false)
  return (
    <label className="field">
      <span>{label}</span>
      <div className="input-wrap">
        <input
          type={password && !visible ? "password" : "text"}
          placeholder={placeholder}
        />
        {password && (
          <button
            type="button"
            onClick={() => setVisible(!visible)}
            aria-label="Mostrar contraseña"
          >
            <Icon name="eye" size={19} />
          </button>
        )}
      </div>
    </label>
  )
}

function AuthScreen({ back }: { back: () => void }) {
  const [register, setRegister] = useState(false)
  const [loading, setLoading] = useState(false)
  return (
    <div className="screen auth-screen">
      <button className="icon-button auth-back" onClick={back}>
        <Icon name="back" />
      </button>
      <div className="auth-brand">
        <div className="brand-mark">
          <Icon name="wind" size={30} />
        </div>
        <Heading className="brand-name">
          Aire<span>Abierto</span>
        </Heading>
      </div>
      <div className="auth-copy">
        <Heading className="auth-title">
          {register ? "Crea tu cuenta" : "Te damos la bienvenida"}
        </Heading>
        <div className="body-copy">
          {register
            ? "Participa y guarda las mediciones de tu sensor."
            : "Consulta tu actividad y conecta con tu sensor personal."}
        </div>
      </div>
      <form
        className="auth-form"
        onSubmit={(e) => {
          e.preventDefault()
          setLoading(true)
          window.setTimeout(() => {
            setLoading(false)
            back()
          }, 800)
        }}
      >
        <Field label="Correo electrónico" placeholder="nombre@correo.es" />
        <Field label="Contraseña" placeholder="Mínimo 8 caracteres" password />
        {register && (
          <label className="checkbox">
            <input type="checkbox" />
            <span>
              Acepto la política de privacidad y el uso responsable de los
              datos.
            </span>
          </label>
        )}
        {!register && (
          <button className="text-button" type="button">
            ¿Has olvidado tu contraseña?
          </button>
        )}
        <Button type="submit" disabled={loading}>
          {loading ? (
            <>
              <span className="spinner" /> Accediendo…
            </>
          ) : register ? (
            "Crear cuenta"
          ) : (
            "Iniciar sesión"
          )}
        </Button>
        {!register && (
          <Button variant="secondary" icon="fingerprint">
            Acceder con huella
          </Button>
        )}
      </form>
      <div className="auth-switch">
        {register ? "¿Ya tienes una cuenta?" : "¿Aún no tienes cuenta?"}{" "}
        <button onClick={() => setRegister(!register)}>
          {register ? "Inicia sesión" : "Regístrate"}
        </button>
      </div>
      <div className="secure-note">
        <Icon name="shield" size={15} /> Tus datos se almacenan de forma segura
      </div>
    </div>
  )
}

function ActivityScreen() {
  return (
    <div className="screen scroll-screen">
      <AppHeader
        title="Mi actividad"
        subtitle="Tu contribución a un aire más limpio"
      />
      <main className="content">
        <Card className="activity-hero">
          <div>
            <div className="eyebrow light">Esta semana</div>
            <Heading className="activity-number">
              42 <small>mediciones</small>
            </Heading>
            <div className="activity-trend">
              ↑ 12% frente a la semana anterior
            </div>
          </div>
          <div className="activity-badge">
            <Icon name="leaf" size={30} />
          </div>
        </Card>
        <div className="stat-row">
          <Card>
            <div className="stat-icon">
              <Icon name="route" />
            </div>
            <strong>12,4 km</strong>
            <span>Recorridos</span>
          </Card>
          <Card>
            <div className="stat-icon green">
              <Icon name="clock" />
            </div>
            <strong>3 h 28 min</strong>
            <span>Registradas</span>
          </Card>
        </div>
        <div className="section-heading">
          <Heading className="section-title">Evolución semanal</Heading>
          <span>PM₂.₅</span>
        </div>
        <Card className="bar-card">
          <div className="bar-chart">
            {[42, 66, 52, 82, 59, 74, 48].map((v, i) => (
              <div key={i} className={i === 3 ? "peak" : ""}>
                <i style={{ height: `${v}%` }} />
                <span>{["L", "M", "X", "J", "V", "S", "D"][i]}</span>
              </div>
            ))}
          </div>
          <div className="chart-summary">
            <div>
              <strong>14,2</strong>
              <span>media µg/m³</span>
            </div>
            <Pill tone="good">Nivel bajo</Pill>
          </div>
        </Card>
        <div className="section-heading">
          <Heading className="section-title">Recorridos recientes</Heading>
          <button className="text-button">Ver todos</button>
        </div>
        <Card className="route-card">
          <div className="route-icon">
            <Icon name="route" />
          </div>
          <div className="route-copy">
            <strong>Casa → Universidad</strong>
            <span>Hoy, 08:34 · 4,2 km</span>
          </div>
          <Pill tone="good">Buena</Pill>
        </Card>
        <Card className="route-card">
          <div className="route-icon">
            <Icon name="route" />
          </div>
          <div className="route-copy">
            <strong>Paseo del Prado</strong>
            <span>Ayer, 18:12 · 2,8 km</span>
          </div>
          <Pill tone="moderate">Moderada</Pill>
        </Card>
        <div className="example-note standalone">
          <Icon name="alert" size={15} /> Actividad y valores mostrados como
          ejemplo
        </div>
      </main>
    </div>
  )
}

function SensorScreen() {
  const [scanning, setScanning] = useState(false)
  const [connected, setConnected] = useState(false)
  const connect = () => {
    setScanning(true)
    window.setTimeout(() => setScanning(false), 1200)
  }
  return (
    <div className="screen scroll-screen sensor-screen">
      <AppHeader
        title="Mi sensor"
        subtitle="Conexión Bluetooth de bajo consumo"
        action={
          <div className={`ble-indicator ${connected ? "online" : ""}`}>
            <i />
            {connected ? "Conectado" : "Sin conexión"}
          </div>
        }
      />
      <main className="content">
        <Card
          className={`sensor-visual-card ${connected ? "connected-card" : ""}`}
        >
          <div className="signal-rings">
            <div className="sensor-device">
              <Icon name="sensor" size={42} />
            </div>
            <i />
            <i />
            <i />
          </div>
          <Heading className="card-title">
            {connected ? "AirSense Mini A12" : "Conecta tu sensor portátil"}
          </Heading>
          <div className="body-copy">
            {connected
              ? "Recibiendo mediciones en tiempo real"
              : "Activa tu sensor y mantenlo cerca del teléfono."}
          </div>
          {connected && (
            <div className="live-reading">
              <i />
              <span>Última medición: ahora</span>
            </div>
          )}
        </Card>
        {connected ? (
          <>
            <div className="section-heading">
              <Heading className="section-title">Sensor conectado</Heading>
              <button
                className="text-button"
                onClick={() => setConnected(false)}
              >
                Desconectar
              </button>
            </div>
            <Card className="connected-sensor">
              <div className="sensor-list-icon connected">
                <Icon name="bluetooth" />
              </div>
              <div>
                <strong>AirSense Mini A12</strong>
                <span>ID: AS-0319 · Señal excelente</span>
              </div>
              <Pill tone="good">
                <Icon name="check" size={13} /> Activo
              </Pill>
            </Card>
            <div className="sensor-info-grid">
              <Card>
                <span>Batería</span>
                <strong>82%</strong>
                <div className="battery-meter">
                  <i />
                </div>
              </Card>
              <Card>
                <span>Mediciones</span>
                <strong>126</strong>
                <small>hoy</small>
              </Card>
            </div>
            <Card className="measurement-card">
              <div>
                <span>
                  Medición actual <i className="live-dot" />
                </span>
                <Heading className="card-title">Calidad buena</Heading>
              </div>
              <strong>
                11 <small>PM₂.₅</small>
              </strong>
            </Card>
          </>
        ) : (
          <>
            <Button onClick={connect} icon="bluetooth">
              {scanning ? (
                <>
                  <span className="spinner" /> Buscando sensores…
                </>
              ) : (
                "Buscar sensores cercanos"
              )}
            </Button>
            <div className="section-heading">
              <Heading className="section-title">Sensores disponibles</Heading>
              {scanning && <span>Buscando…</span>}
            </div>
            {scanning ? (
              <div className="device-skeleton">
                <i />
                <div>
                  <span />
                  <span />
                </div>
              </div>
            ) : (
              <>
                <Card className="sensor-list-item">
                  <div className="sensor-list-icon">
                    <Icon name="sensor" />
                  </div>
                  <div>
                    <strong>AirSense Mini A12</strong>
                    <span>Señal excelente · Cerca</span>
                  </div>
                  <Button
                    variant="secondary"
                    onClick={() => setConnected(true)}
                  >
                    Conectar
                  </Button>
                </Card>
                <Card className="sensor-list-item">
                  <div className="sensor-list-icon muted">
                    <Icon name="sensor" />
                  </div>
                  <div>
                    <strong>Sensor AQ-204</strong>
                    <span>Señal media · 4 m</span>
                  </div>
                  <Button
                    variant="secondary"
                    onClick={() => setConnected(true)}
                  >
                    Conectar
                  </Button>
                </Card>
              </>
            )}
            <Card className="help-card">
              <Icon name="alert" />
              <div>
                <strong>¿No aparece tu sensor?</strong>
                <span>
                  Comprueba que esté encendido, cargado y en modo de
                  vinculación.
                </span>
              </div>
            </Card>
          </>
        )}
      </main>
    </div>
  )
}

function LearnScreen() {
  const pollutants = [
    {
      tag: "PM₂.₅",
      title: "Partículas finas",
      text: "Pueden penetrar profundamente en el sistema respiratorio.",
      tone: "blue",
    },
    {
      tag: "NO₂",
      title: "Dióxido de nitrógeno",
      text: "Relacionado principalmente con el tráfico y la combustión.",
      tone: "moderate",
    },
    {
      tag: "O₃",
      title: "Ozono troposférico",
      text: "Se forma con luz solar y puede irritar las vías respiratorias.",
      tone: "bad",
    },
  ] as const
  return (
    <div className="screen scroll-screen">
      <AppHeader title="Aprender" subtitle="Entiende el aire que respiras" />
      <main className="content">
        <Card className="learn-hero">
          <div className="learn-illustration">
            <Icon name="wind" size={46} />
            <Icon name="leaf" size={30} />
          </div>
          <div>
            <Heading className="card-title">
              Pequeños datos, grandes decisiones
            </Heading>
            <div className="body-copy">
              Conocer los contaminantes te ayuda a reducir tu exposición.
            </div>
          </div>
        </Card>
        <div className="section-heading">
          <Heading className="section-title">Principales contaminantes</Heading>
        </div>
        <div className="learn-list">
          {pollutants.map((p) => (
            <Card className="pollutant-card" key={p.tag}>
              <Pill tone={p.tone}>{p.tag}</Pill>
              <div>
                <strong>{p.title}</strong>
                <span>{p.text}</span>
              </div>
              <Icon name="chevron" size={19} />
            </Card>
          ))}
        </div>
        <div className="section-heading">
          <Heading className="section-title">Cuida tu exposición</Heading>
        </div>
        <Card className="tip-card">
          <div className="tip-number">01</div>
          <div>
            <strong>Consulta antes de salir</strong>
            <span>
              Revisa el mapa y elige rutas con mejores niveles de calidad del
              aire.
            </span>
          </div>
        </Card>
        <Card className="tip-card">
          <div className="tip-number">02</div>
          <div>
            <strong>Evita las horas punta</strong>
            <span>
              Si puedes, desplázate fuera de los momentos de mayor tráfico.
            </span>
          </div>
        </Card>
        <Card className="tip-card">
          <div className="tip-number">03</div>
          <div>
            <strong>Contribuye con tu sensor</strong>
            <span>
              Tus recorridos ayudan a crear una imagen más completa de la
              ciudad.
            </span>
          </div>
        </Card>
      </main>
    </div>
  )
}

function Toggle({ initial = false }: { initial?: boolean }) {
  const [on, setOn] = useState(initial)
  return (
    <button
      className={`toggle ${on ? "on" : ""}`}
      onClick={() => setOn(!on)}
      aria-label={on ? "Desactivar" : "Activar"}
    >
      <i />
    </button>
  )
}

function ProfileScreen({ openAuth }: { openAuth: () => void }) {
  return (
    <div className="screen scroll-screen">
      <AppHeader
        title="Perfil"
        subtitle="Cuenta y preferencias"
        action={
          <button className="icon-button">
            <Icon name="settings" size={21} />
          </button>
        }
      />
      <main className="content">
        <Card className="profile-card">
          <div className="profile-avatar">MC</div>
          <div>
            <Heading className="card-title">María Castro</Heading>
            <span>maria.castro@correo.es</span>
            <Pill tone="blue">Participante ciudadana</Pill>
          </div>
        </Card>
        <div className="group-label">Cuenta</div>
        <Card className="settings-group">
          <div className="setting-row">
            <div className="setting-icon">
              <Icon name="user" />
            </div>
            <div>
              <strong>Datos personales</strong>
              <span>Nombre, correo y contraseña</span>
            </div>
            <Icon name="chevron" size={19} />
          </div>
          <div className="setting-row">
            <div className="setting-icon">
              <Icon name="sensor" />
            </div>
            <div>
              <strong>Sensor vinculado</strong>
              <span>AirSense Mini A12</span>
            </div>
            <Pill tone="good">Activo</Pill>
            <Icon name="chevron" size={19} />
          </div>
        </Card>
        <div className="group-label">Preferencias</div>
        <Card className="settings-group">
          <div className="setting-row">
            <div className="setting-icon">
              <Icon name="bell" />
            </div>
            <div>
              <strong>Notificaciones</strong>
              <span>Avisos de calidad del aire</span>
            </div>
            <Toggle initial />
          </div>
          <div className="setting-row">
            <div className="setting-icon">
              <Icon name="location" />
            </div>
            <div>
              <strong>Ubicación</strong>
              <span>Durante el uso de la app</span>
            </div>
            <Toggle initial />
          </div>
          <div className="setting-row">
            <div className="setting-icon">
              <Icon name="shield" />
            </div>
            <div>
              <strong>Privacidad y datos</strong>
              <span>Gestiona tus permisos</span>
            </div>
            <Icon name="chevron" size={19} />
          </div>
        </Card>
        <Button variant="secondary" onClick={openAuth} icon="user">
          Ver acceso y registro
        </Button>
        <Button variant="danger" icon="logout">
          Cerrar sesión
        </Button>
        <div className="version">
          AireAbierto · Versión 1.0 · Prototipo universitario
        </div>
      </main>
    </div>
  )
}

export default function App() {
  const [view, setView] = useState<View>("map")
  const active: MainTab = ["detail", "auth"].includes(view)
    ? "map"
    : view as MainTab
  const goTab = (tab: MainTab) => setView(tab)
  return (
    <div className="app-stage">
      <div className="phone-shell">
        <StatusBar />
        {view === "map" && <MapScreen openDetail={() => setView("detail")} />}
        {view === "detail" && <DetailScreen back={() => setView("map")} />}
        {view === "auth" && <AuthScreen back={() => setView("profile")} />}
        {view === "activity" && <ActivityScreen />}
        {view === "sensor" && <SensorScreen />}
        {view === "learn" && <LearnScreen />}
        {view === "profile" && (
          <ProfileScreen openAuth={() => setView("auth")} />
        )}
        {!["detail", "auth"].includes(view) && (
          <BottomNav active={active} onChange={goTab} />
        )}
      </div>
    </div>
  )
}
