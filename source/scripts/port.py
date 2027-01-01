from pathlib import Path
import json,shutil,sys
v=sys.argv[1]
d=Path('modern')/v
d.mkdir(exist_ok=True)
r=d/'resources'
shutil.copytree('resources',r,dirs_exist_ok=True)
f=r/'fabric.mod.json'
j=json.loads(f.read_text())
j["depends"].update(minecraft=v,java=">=25",fabricloader=">=0.19.0")
f.write_text(json.dumps(j))
f=r/'assets/cruise/lang/en_us.json'
f.write_text(f.read_text().replace('category.cruise','key.category.cruise.controls'))
src=Path('src/cruise')
for name in ['Shop.java','Pitstop.java','Threat.java','Eta.java','Rules.java','Nav.java','Plans.java','Corridor.java','LowRoute.java','MouseAim.java','Trace.java','Glide.java','Ground.java','Foresight.java','Pads.java','Descent.java','Evac.java','CaveMap.java','CavePath.java','CaveFlight.java','CavePlanner.java','Loiter.java','Prefs.java','Resume.java','FlightLog.java','Notify.java','Eco.java','CruiseApi.java','ApiBridge.java']:shutil.copy(src/name,d/name)
(d/'Correction.java').write_text((src/'Correction.java').read_text().replace('client.network.ClientPlayNetworkHandler','client.multiplayer.ClientPacketListener').replace('ClientPlayNetworkHandler','ClientPacketListener').replace('method_11157','handleMovePlayer'))
(d/'MouseClick.java').write_text((src/'MouseClick.java').read_text().replace('client.Mouse;', 'client.MouseHandler;').replace('Mouse.class','MouseHandler.class').replace('method_1601','onButton').replace('int button,int action,int mods','net.minecraft.client.input.MouseButtonInfo button,int action'))
camera=(src/'ViewMotion.java').read_text().replace('net.minecraft.client.render.Camera','net.minecraft.client.Camera').replace('method_19325','setRotation').replace('camera.isThirdPerson()', 'camera.isDetached()').replace('camera.getFocusedEntity()', 'camera.entity()').replace('camera.getLastTickDelta()', 'cruise$partial')
camera=camera.replace('abstract class ViewMotion {',"""abstract class ViewMotion {
    @org.spongepowered.asm.mixin.Unique private float cruise$partial;
    @Inject(method="alignWithEntity(F)V",at=@At("HEAD"),remap=false)
    private void cruise$frame(float delta,org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci){
        cruise$partial=delta;
    }""")
(d/'ViewMotion.java').write_text(camera)
# 26.x has no single call that draws a frame, so there the whole frame is left out, with its limiter kept.
(d/'Frames.java').write_text((src/'Frames.java').read_text().replace('client.render.GameRenderer','client.Minecraft').replace('GameRenderer.class','Minecraft.class').replace('method_3192','renderFrame')
    .replace('if(Cruise.skipFrame())ci.cancel();','if(Cruise.skipFrame()){net.minecraft.client.FramerateLimiter.limitDisplayFPS(Cruise.frameCap(260));ci.cancel();}'))
(d/'FrameCap.java').write_text((src/'FrameCap.java').read_text().replace('net.minecraft.client.option.InactivityFpsLimiter','com.mojang.blaze3d.platform.FramerateLimitTracker').replace('InactivityFpsLimiter','FramerateLimitTracker').replace('method_61937','getFramerateLimit'))
(d/'StayOpen.java').write_text((src/'StayOpen.java').read_text().replace('MinecraftClient','Minecraft').replace('method_20539','pauseGame'))
s=(src/'Cruise.java').read_text()
s=s[:s.index('import net.fabricmc.fabric.api.client.keybinding')]+'''import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.components.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
'''+s[s.index('import org.lwjgl'):]
for pair in """MinecraftClient Minecraft
g.getMatrices() g.pose()
part.isEmpty() part.hasOnlyAir()
.getChunkManager().getWorldChunk( .getChunkSource().getChunkNow(
.exceedsCube() .hasLargeCollisionShape()
.hasDynamicBounds() .hasDynamicShape()
net.minecraft.world.EmptyBlockView net.minecraft.world.level.EmptyBlockGetter
BlockPos.ORIGIN BlockPos.ZERO
Glide.together=false Glide.together=true
.getSectionArray() .getSections()
.getBottomY() .getMinY()
.getDimension() .dimensionType()
.isFullCube( .isCollisionShapeFullBlock(
net.minecraft.block.BlockState net.minecraft.world.level.block.state.BlockState
net.minecraft.registry.Registries.BLOCK.getId( net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(
m.push();m.translate(width/2f,y,0);m.scale(size,size,1); m.pushMatrix();m.translate(width/2f,y);m.scale(size,size);
m.pop(); m.popMatrix();
net.minecraft.client.gui.screen.DeathScreen net.minecraft.client.gui.screens.DeathScreen
KeyBinding KeyMapping
.getPlayers() .players()
.getUuid() .getUUID()
.getGameProfile().getName() .getGameProfile().name()
.jumpKey .keyJump
.isTouchingWater() .isInWater()
.isStill() .isSource()
.isChunkLoaded( .hasChunkAt(
.isSideSolidFullSquare( .isFaceSturdy(
.getTopY( .getHeight(
net.minecraft.world.Heightmap.Type net.minecraft.world.level.levelgen.Heightmap.Types
Box( AABB(
getBoundingAABB( getBoundingBox(
.isSpaceEmpty( .noCollision(
.getOtherEntities( .getEntities(
net.minecraft.entity.EntityType net.minecraft.world.entity.EntityTypes
net.minecraft.entity.mob.HostileEntity net.minecraft.world.entity.monster.Enemy
"category.cruise" KeyMapping.Category.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("cruise","controls"))
net.minecraft.enchantment net.minecraft.world.item.enchantment
.getStack( .getItem(
.isOf( .is(
.getMaxDamage() .getMaxDamage()
.getDamage() .getDamageValue()
.getHandle() .handle()
.getScaledHeight() .getGuiScaledHeight()
.getScaledWidth() .getGuiScaledWidth()
.mouse; .mouseHandler;
.mouse) .mouseHandler)
,1,GLFW.GLFW_RELEASE,0 ,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT,0),GLFW.GLFW_RELEASE
,1,GLFW.GLFW_PRESS,0 ,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT,0),GLFW.GLFW_PRESS
.currentScreen .gui.screen()
.useKey .keyUse
.getSneakToggled().getValue() .toggleCrouch().get()
.updatePressedStates() .setAll()
.sneakKey .keyShift
.setPressed( .setDown(
.isPressed() .isDown()
.wasPressed() .consumeClick()
Vec3d Vec3
.isWindowFocused() .isWindowActive()
.selectedSlot=hot .setSelectedSlot(hot)
mc().inGameHud.getChatHud().addMessage mc().player.sendSystemMessage
.selectedSlot=oldSlot .setSelectedSlot(oldSlot)
.selectedSlot=slot .setSelectedSlot(slot)
.selectedSlot .getSelectedSlot()
.world== .level==
c.world c.level
mc().world mc().level
.squaredDistanceTo( .distanceToSqr(
.getPos() .position()
.isGliding() .isFallFlying()
.isOnGround() .onGround()
.inGameHud .gui.hud
.getChatHud() .getChat()
Text. Component.
DataComponentTypes DataComponents
.getEquippedStack( .getItemBySlot(
.matchesMouse(1) .matches(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT))
.setScreen( .gui.setScreen(
.matchesKey(GLFW.GLFW_KEY_Q,0) .matches(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_Q))
.isTouchingWaterOrRain() .isInWaterOrRain()
.hasRain( .isRainingAt(
.networkHandler.sendChatCommand .connection.sendCommand
.isInSingleplayer() .hasSingleplayerServer()
.networkHandler.getConnection() .connection.getConnection()
MathHelper Mth
.getYaw() .getYRot()
.setYaw( .setYRot(
.getMouseSensitivity().getValue() .sensitivity().get()
.changeLookDirection( .turn(
.getPitch() .getXRot()
.setPitch( .setXRot(
.sendMessage( .sendOverlayMessage(
.getBoundKeyLocalizedText() .getTranslatedKeyMessage()
.getBlockY() .getBlockY()
.getItemUseTime() .getTicksUsingItem()
.getVelocity() .getDeltaMovement()
.isUsingRiptide() .isAutoSpinAttack()
.targetedEntity .crosshairPickEntity
.crosshairTarget .hitResult
net.minecraft.util.hit net.minecraft.world.phys
GenericContainerScreen ContainerScreen
.getScreenHandler() .getMenu()
.getRows() .getRowCount()
.getCursorStack() .getCarried()
.interactionManager.clickSlot(h.syncId .gameMode.handleContainerInput(h.containerId
SlotActionType ContainerInput
.playerScreenHandler .inventoryMenu
.gui.screen()Handler .containerMenu
.closeHandledScreen() .closeContainer()
h.syncId h.containerId
SliderWidget AbstractSliderButton
TextFieldWidget EditBox
textRenderer font
.setMaxLength( .setMaxLength(
.setText( .setValue(
.getText() .getValue()
addDrawableChild addRenderableWidget
ButtonWidget Button
.PressAction .OnPress
.dimensions( .bounds(
->close() ->onClose()
shouldPause isPauseScreen
render(DrawContext extractRenderState(GuiGraphicsExtractor
super.render( super.extractRenderState(
.drawCenteredTextWithShadow( .centeredText(
.drawTextWithShadow( .text(
.trimToWidth( .plainSubstrByWidth(
font.getWidth( font.width(
clearAndInit() rebuildWidgets()
.getOverlay() .gui.overlay()
mc().level.runQueuedChunkUpdates();mc().level.getLightingProvider().doLightUpdates(); mc().level.update();
net.minecraft.registry.Registries.ITEM.getId( net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
.getName().getString() .getHoverName().getString()
hasAnyEnchantmentsWith( has(
net.minecraft.component.EnchantmentEffectComponentTypes net.minecraft.world.item.enchantment.EnchantmentEffectComponents
.getHungerManager() .getFoodData()
Tooltip.of( Tooltip.create(
net.minecraft.registry.Registries.ENTITY_TYPE.getId( net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(
net.minecraft.entity.Entity net.minecraft.world.entity.Entity
net.minecraft.entity.mob.MobEntity net.minecraft.world.entity.Mob
net.minecraft.entity.mob.SlimeEntity net.minecraft.world.entity.monster.cubemob.Slime
.isAttacking() .isAggressive()
.interactionManager.interactItem( .gameMode.useItem(
net.minecraft.util.Hand.MAIN_HAND net.minecraft.world.InteractionHand.MAIN_HAND
.getCurrentServerEntry() .getCurrentServer()
server.address server.ip
c.getServer() c.getSingleplayerServer()
.getSavePath(net.minecraft.util.WorldSavePath.ROOT) .getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
command.v2.ClientCommandManager.literal( command.v2.ClientCommands.literal(""".splitlines():
    a,b=pair.split(' ',1)
    s=s.replace(a,b)
s=s.replace('" to stop"),true);','" to stop"));')
s=s.replace('" to land"),true);','" to land"));').replace('" to stop")),true);','" to stop")));')
import re
s=re.sub(r',0x([0-9a-f]{6})\)',r',0xff\1)',s)
(d/'Cruise.java').write_text(s)
s=s.replace("c.gui.hud.getChat().addMessage(","if(c.player!=null)c.player.sendSystemMessage(").replace('BLOCK_NOTE_BLOCK_PLING','NOTE_BLOCK_PLING').replace('horizontalLength()','horizontalDistance()')
if v=='26.3':s=s.replace('Type.KEYSYM','Type.KEYBOARD')
# The right mouse button is 1 in 26.2 and 3 in 26.3, so the pairs above use InputConstants.MOUSE_BUTTON_RIGHT.
# 26.3 replaced GLFW with SDL (no org.lwjgl.glfw at runtime): use Minecraft's own input constants and SDL window calls.
if v=='26.3':s=s.replace('import org.lwjgl.glfw.GLFW;\n','').replace('GLFW.glfwGetKey(c.getWindow().handle(),GLFW.GLFW_KEY_Q)==GLFW.GLFW_PRESS','InputConstants.isKeyDown(InputConstants.KEY_Q)').replace('GLFW.glfwGetKey(win,GLFW.GLFW_KEY_1+i)==1','InputConstants.isKeyDown(InputConstants.KEY_1+i)')
if v=='26.3':s=s.replace('GLFW.glfwRequestWindowAttention(window);\n            GLFW.glfwRestoreWindow(window);\n            GLFW.glfwFocusWindow(window);','try{org.lwjgl.sdl.SDLVideo.SDL_FlashWindow(window,org.lwjgl.sdl.SDLVideo.SDL_FLASH_UNTIL_FOCUSED);org.lwjgl.sdl.SDLVideo.SDL_RestoreWindow(window);org.lwjgl.sdl.SDLVideo.SDL_RaiseWindow(window);}catch(LinkageError e){}').replace('GLFW.glfwRequestWindowAttention(window);','try{org.lwjgl.sdl.SDLVideo.SDL_FlashWindow(window,org.lwjgl.sdl.SDLVideo.SDL_FLASH_BRIEFLY);}catch(LinkageError e){}')
if v=='26.3':s=s.replace('GLFW.GLFW_KEY_UNKNOWN','InputConstants.UNKNOWN.getValue()').replace('GLFW.GLFW_KEY_Q','InputConstants.KEY_Q').replace('GLFW.GLFW_PRESS','InputConstants.PRESS').replace('GLFW.GLFW_RELEASE','InputConstants.RELEASE')
if v=='26.3' and 'GLFW' in s:raise SystemExit('26.3 port: GLFW still referenced')
for color in ('RED','GREEN','LIME'):
    s=s.replace('Items.'+color+'_STAINED_GLASS_PANE','Items.STAINED_GLASS_PANE.'+color.lower()+'()')
(d/'Cruise.java').write_text(s)
shutil.copy('modern/Points.java',d/'Points.java')
s=s.replace("DrawContext g","GuiGraphicsExtractor g").replace("afterRender(screen)","afterExtract(screen)").replace(".getRegistryKey()",".dimension()").replace(".getScaleFactor()",".getGuiScale()")
(d/"Cruise.java").write_text(s)

s=s.replace("net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register(", 'net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath("cruise","debug"),')
(d/"Cruise.java").write_text(s)
shutil.copy("modern/WorldLines.java",d/"WorldLines.java")
