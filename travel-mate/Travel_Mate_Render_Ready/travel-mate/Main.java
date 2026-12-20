import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/** Travel Mate: beginner-friendly Core Java HTTP backend. Data is intentionally in memory. */
public class Main {
    private static final int PORT = getPort();

    private static int getPort() {
        String value = System.getenv("PORT");
        if (value == null || value.isBlank()) return 8081;
        try { return Integer.parseInt(value); }
        catch (NumberFormatException e) { return 8081; }
    }
    private static final Map<String, User> USERS = new ConcurrentHashMap<>();
    private static final Map<String, String> SESSIONS = new ConcurrentHashMap<>();
    private static final List<Map<String,Object>> TRIPS = new CopyOnWriteArrayList<>();
    private static final List<Map<String,Object>> BOOKINGS = new CopyOnWriteArrayList<>();
    private static final List<Map<String,Object>> ITINERARY = new CopyOnWriteArrayList<>();
    private static final SecureRandom RANDOM = new SecureRandom();

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), 0);
        server.createContext("/api", Main::handleApi);
        server.createContext("/", Main::serveWebsite);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Travel Mate is listening on port " + PORT);
        System.out.println("Press Ctrl+C to stop the server.");
    }

    private static void handleApi(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        if (ex.getRequestMethod().equalsIgnoreCase("OPTIONS")) { ex.sendResponseHeaders(204, -1); return; }
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        Map<String,String> form = readForm(ex);
        try {
            if (path.equals("/api/destinations") && method.equals("GET")) { sendJson(ex,200, destinations()); return; }
            if (path.equals("/api/packages") && method.equals("GET")) { sendJson(ex,200, packages()); return; }
            if (path.equals("/api/register") && method.equals("POST")) { register(ex,form); return; }
            if (path.equals("/api/login") && method.equals("POST")) { login(ex,form); return; }
            if (path.equals("/api/logout") && method.equals("POST")) { String token=token(ex); SESSIONS.remove(token); sendJson(ex,200,obj("message","Logged out")); return; }
            String email = authenticatedEmail(ex);
            if (email == null) { sendJson(ex,401,obj("message","Please log in to continue.")); return; }
            if (path.equals("/api/profile") && method.equals("GET")) { sendJson(ex,200,obj("user",publicUser(USERS.get(email)))); return; }
            if (path.equals("/api/profile") && method.equals("POST")) { User u=USERS.get(email); String name=form.getOrDefault("name",u.name).trim(); if(name.isEmpty()){sendJson(ex,400,obj("message","Name is required."));return;} u.name=name;u.phone=form.getOrDefault("phone","").trim();sendJson(ex,200,obj("user",publicUser(u)));return; }
            if (path.equals("/api/trips") && method.equals("GET")) { sendJson(ex,200,obj("items",owned(TRIPS,email))); return; }
            if (path.equals("/api/trips") && method.equals("POST")) { saveTrip(ex,form,email); return; }
            if (path.equals("/api/bookings") && method.equals("GET")) { sendJson(ex,200,obj("items",owned(BOOKINGS,email))); return; }
            if (path.equals("/api/bookings") && method.equals("POST")) { String service=form.getOrDefault("service","").trim();if(service.isEmpty()){sendJson(ex,400,obj("message","Please enter a service name."));return;}Map<String,Object> b=obj("id",UUID.randomUUID().toString(),"email",email,"service",service,"reference",form.getOrDefault("reference",""),"createdAt",java.time.LocalDate.now().toString());BOOKINGS.add(b);sendJson(ex,201,obj("item",withoutEmail(b)));return; }
            if (path.equals("/api/itinerary") && method.equals("GET")) { sendJson(ex,200,obj("items",owned(ITINERARY,email))); return; }
            if (path.equals("/api/itinerary") && method.equals("POST")) { String day=form.getOrDefault("day","").trim(),activity=form.getOrDefault("activity","").trim();if(day.isEmpty()||activity.isEmpty()){sendJson(ex,400,obj("message","Day and activity are required."));return;}Map<String,Object> item=obj("id",UUID.randomUUID().toString(),"email",email,"day",day,"activity",activity);ITINERARY.add(item);sendJson(ex,201,obj("item",withoutEmail(item)));return; }
            if (method.equals("DELETE") && path.matches("/api/(trips|bookings|itinerary)/[^/]+")) { String[] parts=path.split("/");String type=parts[2],id=parts[3];List<Map<String,Object>> list=type.equals("trips")?TRIPS:type.equals("bookings")?BOOKINGS:ITINERARY;boolean removed=list.removeIf(item->email.equals(item.get("email"))&&id.equals(item.get("id")));if(!removed){sendJson(ex,404,obj("message","Record not found."));return;}sendJson(ex,200,obj("message","Removed"));return; }
            sendJson(ex,404,obj("message","API endpoint not found."));
        } catch (Exception e) { e.printStackTrace(); sendJson(ex,500,obj("message","Server error. Please try again.")); }
    }

    private static void register(HttpExchange ex, Map<String,String> form) throws Exception {
        String name=form.getOrDefault("name","").trim(), email=form.getOrDefault("email","").trim().toLowerCase(Locale.ROOT), password=form.getOrDefault("password","");
        if(name.isEmpty()||email.isEmpty()||password.length()<6){sendJson(ex,400,obj("message","Enter your name, a valid email and a password with at least 6 characters."));return;}
        if(USERS.containsKey(email)){sendJson(ex,409,obj("message","An account with this email already exists."));return;}
        User user=new User(name,email,hashPassword(password),"");USERS.put(email,user);String t=newToken();SESSIONS.put(t,email);sendJson(ex,201,obj("token",t,"user",publicUser(user)));
    }
    private static void login(HttpExchange ex, Map<String,String> form) throws Exception {
        String email=form.getOrDefault("email","").trim().toLowerCase(Locale.ROOT),password=form.getOrDefault("password","");User user=USERS.get(email);
        if(user==null||!verifyPassword(password,user.passwordHash)){sendJson(ex,401,obj("message","Email or password is incorrect."));return;}
        String t=newToken();SESSIONS.put(t,email);sendJson(ex,200,obj("token",t,"user",publicUser(user)));
    }
    private static void saveTrip(HttpExchange ex,Map<String,String> f,String email)throws IOException{
        String destination=f.getOrDefault("destination","").trim(),start=f.getOrDefault("startDate","").trim(),end=f.getOrDefault("endDate","").trim();
        if(destination.isEmpty()||start.isEmpty()||end.isEmpty()){sendJson(ex,400,obj("message","Destination and travel dates are required."));return;}
        if(end.compareTo(start)<0){sendJson(ex,400,obj("message","End date must be after start date."));return;}
        int travellers;try{travellers=Integer.parseInt(f.getOrDefault("travellers","1"));if(travellers<1||travellers>20)throw new Exception();}catch(Exception e){sendJson(ex,400,obj("message","Travellers must be between 1 and 20."));return;}
        Map<String,Object> trip=obj("id",UUID.randomUUID().toString(),"email",email,"destination",destination,"startDate",start,"endDate",end,"travellers",travellers,"travelStyle",f.getOrDefault("travelStyle","Relaxing"),"notes",f.getOrDefault("notes",""));TRIPS.add(trip);sendJson(ex,201,obj("item",withoutEmail(trip)));
    }
    private static List<Map<String,Object>> owned(List<Map<String,Object>> source,String email){List<Map<String,Object>> result=new ArrayList<>();for(Map<String,Object> item:source)if(email.equals(item.get("email")))result.add(withoutEmail(item));return result;}
    private static Map<String,Object> withoutEmail(Map<String,Object> source){Map<String,Object> copy=new LinkedHashMap<>(source);copy.remove("email");return copy;}
    private static String token(HttpExchange ex){String h=ex.getRequestHeaders().getFirst("Authorization");return h!=null&&h.startsWith("Bearer ")?h.substring(7):"";}
    private static String authenticatedEmail(HttpExchange ex){return SESSIONS.get(token(ex));}
    private static String newToken(){byte[] b=new byte[32];RANDOM.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    private static String hashPassword(String password)throws Exception{byte[] salt=new byte[16];RANDOM.nextBytes(salt);PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,120000,256);byte[] hash=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();return Base64.getEncoder().encodeToString(salt)+":"+Base64.getEncoder().encodeToString(hash);}
    private static boolean verifyPassword(String password,String stored)throws Exception{String[] p=stored.split(":");if(p.length!=2)return false;byte[] salt=Base64.getDecoder().decode(p[0]),expected=Base64.getDecoder().decode(p[1]);PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,120000,256);byte[] actual=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();return MessageDigest.isEqual(expected,actual);}
    private static Map<String,Object> publicUser(User u){return obj("name",u.name,"email",u.email,"phone",u.phone);}
    private static Map<String,String> readForm(HttpExchange ex)throws IOException{String body=new String(ex.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);Map<String,String> map=new HashMap<>();for(String pair:body.split("&")){if(pair.isEmpty())continue;String[] p=pair.split("=",2);map.put(URLDecoder.decode(p[0],StandardCharsets.UTF_8),p.length>1?URLDecoder.decode(p[1],StandardCharsets.UTF_8):"");}return map;}
    private static void serveWebsite(HttpExchange ex)throws IOException{String path=ex.getRequestURI().getPath();if(path.equals("/"))path="/index.html";Path root=Paths.get("public").toAbsolutePath().normalize();Path file=root.resolve(path.substring(1)).normalize();if(!file.startsWith(root)||!Files.isRegularFile(file)){byte[] notFound="Not found".getBytes(StandardCharsets.UTF_8);ex.sendResponseHeaders(404,notFound.length);ex.getResponseBody().write(notFound);ex.close();return;}String type=file.toString().endsWith(".css")?"text/css; charset=utf-8":file.toString().endsWith(".js")?"application/javascript; charset=utf-8":"text/html; charset=utf-8";byte[] bytes=Files.readAllBytes(file);ex.getResponseHeaders().set("Content-Type",type);ex.getResponseHeaders().set("Cache-Control","no-cache");ex.sendResponseHeaders(200,bytes.length);ex.getResponseBody().write(bytes);ex.close();}
    private static void sendJson(HttpExchange ex,int status,Object data)throws IOException{byte[] bytes=toJson(data).getBytes(StandardCharsets.UTF_8);ex.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");ex.sendResponseHeaders(status,bytes.length);ex.getResponseBody().write(bytes);ex.close();}
    private static Map<String,Object> obj(Object... pairs){Map<String,Object> map=new LinkedHashMap<>();for(int i=0;i+1<pairs.length;i+=2)map.put(String.valueOf(pairs[i]),pairs[i+1]);return map;}
    private static String toJson(Object value){if(value==null)return"null";if(value instanceof String||value instanceof Character)return"\""+escape(String.valueOf(value))+"\"";if(value instanceof Number||value instanceof Boolean)return value.toString();if(value instanceof Map){StringJoiner j=new StringJoiner(",","{","}");((Map<?,?>)value).forEach((k,v)->j.add(toJson(String.valueOf(k))+":"+toJson(v)));return j.toString();}if(value instanceof Iterable){StringJoiner j=new StringJoiner(",","[","]");for(Object v:(Iterable<?>)value)j.add(toJson(v));return j.toString();}return toJson(String.valueOf(value));}
    private static String escape(String s){return s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r").replace("\t","\\t");}
    private static List<Map<String,Object>> destinations(){List<Map<String,Object>> a=new ArrayList<>();String[][] rows={{"Goa","India · Beaches"},{"Manali","India · Mountains"},{"Jaipur","India · Heritage"},{"Kerala","India · Backwaters"},{"Varanasi","India · Culture"},{"Ooty","India · Hills"},{"Agra","India · Landmark"},{"Darjeeling","India · Tea gardens"}};for(String[] r:rows)a.add(obj("name",r[0],"region",r[1]));return a;}
    private static List<Map<String,Object>> packages(){return Arrays.asList(obj("name","Coastal Escape","days","3 days","destination","Goa"),obj("name","Mountain Pause","days","4 days","destination","Manali"),obj("name","Royal Weekend","days","2 days","destination","Jaipur"));}
    private static class User{String name,email,passwordHash,phone;User(String n,String e,String p,String ph){name=n;email=e;passwordHash=p;phone=ph;}}
}
